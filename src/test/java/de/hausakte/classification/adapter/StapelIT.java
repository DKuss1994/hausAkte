package de.hausakte.classification.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.Werkzeuge;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Stapelablage;
import de.hausakte.jobs.application.Abarbeitung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Ende-zu-Ende: drei Fotos in einem Rutsch → zwei Seiten eines Briefs werden ein Dokument, die Abrechnung bleibt einzeln. */
class StapelIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;
    @Autowired Abarbeitung abarbeitung;
    @Autowired JdbcClient jdbc;
    @Autowired Stapelablage stapelablage;

    DokumentId hochladen(UUID stapel, int position, String name, String... zeilen) throws Exception {
        var bild = Werkzeuge.textbild(Werkzeuge.ordner("stapel").resolve(name + ".png"), zeilen);
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name + ".png", "image/png",
                        Files.readAllBytes(bild))).param("erzwingen", "true").param("stapel", stapel.toString()).param("position", String.valueOf(position))
                .with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        return DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
    }

    /** Arbeitet alle fälligen Jobs ab – auch die, die erst durch Ereignisse (asynchron) entstehen. */
    void allesAbarbeiten() throws InterruptedException {
        Instant ende = Instant.now().plus(Duration.ofMinutes(10));
        int ruhig = 0;
        while (ruhig < 10 && Instant.now().isBefore(ende)) {
            if (abarbeitung.einenBearbeiten()) ruhig = 0;
            else { ruhig++; Thread.sleep(300); }
        }
    }

    @Test
    void zusammengehoerige_fotos_werden_ein_dokument_mit_mehreren_seiten() throws Exception {
        var stapel = UUID.randomUUID();
        var brief1 = hochladen(stapel, 0, "brief-1", "Stadt Musterstadt Bürgeramt", "Herr Daniel Test",
                "Aktenzeichen: AZ-4711", "Bescheid über die Anmeldung", "Seite 1 von 2");
        var brief2 = hochladen(stapel, 1, "brief-2", "Aktenzeichen: AZ-4711", "Weitere Hinweise zum Bescheid",
                "Mit freundlichen Grüßen", "Seite 2 von 2");
        var abrechnung = hochladen(stapel, 2, "abrechnung", "Lohn- und Gehaltsabrechnung 02.2026", "Herr Daniel Test",
                "GESAMTBRUTTO 2.384,34", "NETTOVERDIENST 1.757,07");

        allesAbarbeiten();

        var brief = ablage.finde(brief1).orElseThrow();
        assertThat(brief.originale()).as("zwei Seiten").hasSize(2);
        assertThat(brief.text()).contains("Seite 1 von 2").contains("Seite 2 von 2");
        assertThat(ablage.finde(brief2)).as("zweites Foto ist jetzt Seite 2").isEmpty();
        assertThat(brief.art()).isEqualTo("behoerde");
        assertThat(ablage.finde(abrechnung).orElseThrow().art()).isEqualTo("gehaltsabrechnung");
        assertThat(stapelablage.stapelVon(brief1)).as("Stapel ist abgeschlossen").isEmpty();
    }

    @Test
    void zusammenfuehren_mit_einem_foto_das_schon_folgeseite_ist() throws Exception {
        var eins = hochladen(UUID.randomUUID(), 0, "kette-1", "Stadt Musterstadt", "Seite 1 von 3");
        var zwei = hochladen(UUID.randomUUID(), 0, "kette-2", "Stadt Musterstadt", "Seite 2 von 3");
        var drei = hochladen(UUID.randomUUID(), 0, "kette-3", "Stadt Musterstadt", "Seite 3 von 3");
        allesAbarbeiten();

        stapelablage.zusammenfuehren(List.of(eins, zwei));  // automatisch: Foto 2 wird Seite 2 von Foto 1
        stapelablage.zusammenfuehren(List.of(zwei, drei));  // Antwort „gehört zum Foto davor“ – Foto 2 gibt es nicht mehr

        assertThat(ablage.finde(eins).orElseThrow().originale()).as("alle drei Seiten in Foto 1").hasSize(3);
        assertThat(ablage.finde(drei)).isEmpty();
        allesAbarbeiten();
    }
}
