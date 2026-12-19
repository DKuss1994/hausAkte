package de.hausakte;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.jobs.application.Abarbeitung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ende-zu-Ende: Upload → Warteschlange → Aufbereitung + OCR (echte Werkzeuge) → fertig, mit PDF und Vorschau. */
class VerarbeitungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;
    @Autowired Abarbeitung abarbeitung;
    @Autowired JdbcClient jdbc;

    DokumentId hochladen(String name, byte[] inhalt) throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name, "image/png", inhalt))
                        .with(user("daniel")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        return DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
    }

    /** Das Einreihen geschieht asynchron nach dem Speichern (persistentes Event) – kurz darauf warten. */
    void warteAufJob(DokumentId id) throws InterruptedException {
        Instant ende = Instant.now().plus(Duration.ofSeconds(15));
        while (Instant.now().isBefore(ende)) {
            if (jdbc.sql("select count(*) from job where dokument_id = :id and status = 'WARTET'")
                    .param("id", id.wert()).query(Integer.class).single() > 0) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Kein Job für " + id);
    }

    void abarbeiten() {
        while (abarbeitung.einenBearbeiten()) {
            // andere Testdokumente (Kunstbytes statt Bilder) scheitern und werden auf später verschoben
        }
    }

    @Test
    void hochgeladenes_foto_wird_verarbeitet_und_ist_danach_durchsuchbar() throws Exception {
        var bild = Werkzeuge.textbild(Werkzeuge.ordner("eingang").resolve("plan.png"),
                // voller Name der Testperson: nur der Vorname wird unsicher, sobald andere Tests weitere Personen anlegen
                "Dienstplanauskunft für Test, Daniel", "Gesamtzeit: 126,45");
        DokumentId id = hochladen("Plan.png", Files.readAllBytes(bild));
        warteAufJob(id);

        abarbeiten();

        var detail = ablage.finde(id).orElseThrow();
        assertThat(detail.status()).isEqualTo("fertig");
        assertThat(detail.text()).contains("Dienstplanauskunft", "126,45");
        assertThat(detail.konfidenz()).isGreaterThan(80);
        assertThat(DATEN.resolve(detail.pdfPfad())).exists();
        assertThat(jdbc.sql("select count(*) from seite where dokument_id = :id").param("id", id.wert())
                .query(Integer.class).single()).isEqualTo(1);

        mvc.perform(get("/dokumente/" + id).with(user("daniel")))
                .andExpect(content().string(containsString("Dienstplanauskunft")))
                .andExpect(content().string(containsString("PDF öffnen")))
                .andExpect(content().string(containsString("Neu verarbeiten")));
        mvc.perform(get("/dokumente/" + id + "/pdf").with(user("daniel")))
                .andExpect(header().string("Content-Type", "application/pdf"));
        mvc.perform(get("/dokumente/" + id + "/vorschau").with(user("daniel")))
                .andExpect(header().string("Content-Type", "image/jpeg"));
    }

    @Test
    void neu_verarbeiten_stellt_das_dokument_wieder_in_die_warteschlange() throws Exception {
        var bild = Werkzeuge.textbild(Werkzeuge.ordner("eingang").resolve("rechnung.png"), "Stromrechnung Dezember");
        DokumentId id = hochladen("Rechnung.png", Files.readAllBytes(bild));
        warteAufJob(id);
        abarbeiten();

        mvc.perform(post("/dokumente/" + id + "/neu-verarbeiten").with(user("daniel")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(ablage.finde(id).orElseThrow().status()).isEqualTo("wartet");
        warteAufJob(id);
    }

    @Test
    void kaputte_datei_endet_nach_drei_versuchen_mit_fehler_und_grund() throws Exception {
        byte[] kaputtesJpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, 5};
        DokumentId id = hochladen("kaputt.jpg", kaputtesJpg);
        warteAufJob(id);
        for (int versuch = 0; versuch < 3; versuch++) {
            jdbc.sql("update job set nicht_vor = now() - interval '1 second' where dokument_id = :id and status = 'WARTET'")
                    .param("id", id.wert()).update();
            abarbeiten();
        }

        var detail = ablage.finde(id).orElseThrow();
        assertThat(detail.status()).isEqualTo("Fehler");
        assertThat(detail.fehlergrund()).contains("Bild konnte nicht gelesen werden");
        mvc.perform(get("/dokumente/" + id).with(user("daniel")))
                .andExpect(content().string(containsString("Verarbeitung fehlgeschlagen")));
    }
}
