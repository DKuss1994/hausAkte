package de.hausakte.capture.adapter.web;

import de.hausakte.IntegrationsTest;
import de.hausakte.Werkzeuge;
import de.hausakte.archive.Ablage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class EingangsordnerIT extends IntegrationsTest {

    @Autowired EingangsordnerAbholer abholer;
    @Autowired Ablage ablage;

    Path ablegen(String name, byte[] inhalt) throws Exception {
        Path datei = Files.createDirectories(DATEN.resolve("inbox")).resolve(name);
        Files.write(datei, inhalt);
        Files.setLastModifiedTime(datei, FileTime.from(Instant.now().minusSeconds(30)));
        return datei;
    }

    @Test
    void gescannte_datei_wird_abgeholt_gespeichert_und_aus_dem_eingang_entfernt() throws Exception {
        Path bild = Werkzeuge.textbild(Werkzeuge.ordner("inbox-quelle").resolve("q.png"), "Scan vom Drucker " + System.nanoTime());
        Path scan = ablegen("Scan_0001.png", Files.readAllBytes(bild));

        abholer.einmal(); // erster Blick: Größe merken
        assertThat(abholer.einmal()).isEqualTo(1);

        assertThat(scan).doesNotExist();
        assertThat(ablage.neueste(20)).anySatisfy(d -> {
            assertThat(d.titel()).isEqualTo("Scan_0001");
            assertThat(d.erfasstVon()).isEqualTo("scanner");
        });
    }

    @Test
    void nicht_unterstuetzte_datei_wandert_nach_abgelehnt() throws Exception {
        Path text = ablegen("notiz.txt", "kein Scan".getBytes());
        abholer.einmal();
        abholer.einmal();
        assertThat(text).doesNotExist();
        assertThat(DATEN.resolve("inbox/abgelehnt/notiz.txt")).exists();
    }
}
