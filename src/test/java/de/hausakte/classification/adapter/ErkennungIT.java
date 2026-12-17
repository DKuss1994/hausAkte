package de.hausakte.classification.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.Werkzeuge;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.classification.application.KlaerungRepository;
import de.hausakte.identity.Personen;
import de.hausakte.jobs.application.Abarbeitung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

/** Ende-zu-Ende: Foto → OCR → Erkennung → Einsortierung bzw. Rückfrage → Antwort → Lernen. */
class ErkennungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;
    @Autowired Ablagestruktur struktur;
    @Autowired Abarbeitung abarbeitung;
    @Autowired JdbcClient jdbc;
    @Autowired KlaerungRepository klaerungen;
    @Autowired Personen personen;

    DokumentId verarbeiten(String name, String... zeilen) throws Exception {
        var bild = Werkzeuge.textbild(Werkzeuge.ordner("erkennung").resolve(name + ".png"), zeilen);
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name + ".png", "image/png",
                Files.readAllBytes(bild))).param("erzwingen", "true").with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        DokumentId id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        for (String schritt : new String[]{"OCR", "ERKENNUNG"}) {
            Instant ende = Instant.now().plus(Duration.ofSeconds(20));
            while (jdbc.sql("select count(*) from job where dokument_id = :id and schritt = :s").param("id", id.wert())
                    .param("s", schritt).query(Integer.class).single() == 0) {
                if (Instant.now().isAfter(ende)) throw new AssertionError("Kein Job " + schritt);
                Thread.sleep(100);
            }
            while (abarbeitung.einenBearbeiten()) { }
        }
        return id;
    }

    String pfad(DokumentId id) {
        var d = ablage.finde(id).orElseThrow();
        return d.ordner() == null ? "" : struktur.baum().pfad(d.ordner());
    }

    @Test
    void eindeutiges_dokument_wird_automatisch_einsortiert() throws Exception {
        DokumentId id = verarbeiten("abrechnung", "Lohn- und Gehaltsabrechnung 02.2026", "Herr Daniel Test",
                "GESAMTBRUTTO 2.384,34", "NETTOVERDIENST 1.757,07");

        assertThat(pfad(id)).isEqualTo("Daniel Test / Arbeit / Gehaltsabrechnungen / 2026");
        assertThat(ablage.finde(id).orElseThrow().status()).isEqualTo("fertig");
    }

    @Test
    void unsicheres_dokument_fragt_nach_und_lernt_aus_der_antwort() throws Exception {
        DokumentId erstes = verarbeiten("unsicher", "Lohn- und Gehaltsabrechnung 03.2026", "Musterweg 1",
                "Personalnummer 98765", "GESAMTBRUTTO 2.000,00 NETTOVERDIENST 1.500,00");
        assertThat(ablage.finde(erstes).orElseThrow().status()).isEqualTo("Klärung nötig");
        var frage = klaerungen.offeneFuer(erstes).orElseThrow();
        mvc.perform(get("/klaerungen").with(user("daniel"))).andExpect(content().string(containsString("Wem gehört das?")));

        String daniel = personen.alle().stream().filter(p -> p.name().equals("Daniel Test")).findFirst().orElseThrow().id().toString();
        mvc.perform(post("/klaerungen/" + frage.id()).with(user("daniel")).with(csrf())
                .param("art", "gehaltsabrechnung").param("person", daniel));

        assertThat(pfad(erstes)).isEqualTo("Daniel Test / Arbeit / Gehaltsabrechnungen / 2026");
        assertThat(klaerungen.offeneFuer(erstes)).isEmpty();
        assertThat(jdbc.sql("select person_id::text from lernbeispiel where quelle = :q").param("q", erstes.toString())
                .query(String.class).single()).as("Lernbeispiel merkt sich die Person").isEqualTo(daniel);

        DokumentId zweites = verarbeiten("gelernt", "Lohn- und Gehaltsabrechnung 04.2026", "Personalnummer 98765",
                "GESAMTBRUTTO 2.100,00 NETTOVERDIENST 1.550,00");
        assertThat(pfad(zweites)).as("Personalnummer wurde gelernt").isEqualTo("Daniel Test / Arbeit / Gehaltsabrechnungen / 2026");
    }

    @Test
    void automatisch_eingeordnete_auf_der_bestaetigen_seite_einzeln_und_als_gruppe() throws Exception {
        DokumentId a = verarbeiten("bestaetigen-a", "Lohn- und Gehaltsabrechnung 05.2026", "Herr Daniel Test",
                "GESAMTBRUTTO 2.384,34", "NETTOVERDIENST 1.757,07");
        DokumentId b = verarbeiten("bestaetigen-b", "Lohn- und Gehaltsabrechnung 06.2026", "Herr Daniel Test",
                "GESAMTBRUTTO 2.400,00", "NETTOVERDIENST 1.760,00");
        jdbc.sql("update dokument set status = 'BITTE_BESTAETIGEN' where id in (:a, :b)").param("a", a.wert()).param("b", b.wert()).update();

        mvc.perform(get("/bestaetigen").with(user("daniel")))
                .andExpect(content().string(containsString("Daniel Test")))
                .andExpect(content().string(containsString("Abgelegt unter Daniel Test / Arbeit / Gehaltsabrechnungen / 2026")))
                .andExpect(content().string(containsString(a.toString())));

        mvc.perform(post("/bestaetigen/gruppe").param("ids", a.toString(), b.toString()).with(user("daniel")).with(csrf()));
        assertThat(ablage.finde(a).orElseThrow().status()).isEqualTo("fertig");
        assertThat(ablage.finde(b).orElseThrow().status()).isEqualTo("fertig");
        assertThat(pfad(a)).isEqualTo("Daniel Test / Arbeit / Gehaltsabrechnungen / 2026");
        String daniel = personen.alle().stream().filter(p -> p.name().equals("Daniel Test")).findFirst().orElseThrow().id().toString();
        assertThat(jdbc.sql("select person_id::text from lernbeispiel where quelle = :q").param("q", a.toString()).query(String.class).single())
                .isEqualTo(daniel);

        // einzeln umordnen
        jdbc.sql("update dokument set status = 'BITTE_BESTAETIGEN' where id = :a").param("a", a.wert()).update();
        mvc.perform(post("/bestaetigen/" + a).param("art", "sonstiges").param("person", daniel).with(user("daniel")).with(csrf()));
        assertThat(ablage.finde(a).orElseThrow().art()).isEqualTo("sonstiges");
        assertThat(ablage.finde(a).orElseThrow().status()).isEqualTo("fertig");

        // Gelerntes wieder weg, sonst wird das „unsichere“ Dokument im Nachbartest plötzlich sicher
        jdbc.sql("delete from lernbeispiel where quelle in (:q)").param("q", List.of(a.toString(), b.toString())).update();
        jdbc.sql("delete from dokument where id in (:i)").param("i", List.of(a.wert(), b.wert())).update();
    }
}
