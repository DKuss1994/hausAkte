package de.hausakte.capture.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EingangsordnerTest {

    final Instant jetzt = Instant.parse("2026-12-15T15:00:00Z");
    final Eingangsordner ordner = new Eingangsordner();

    static Eingangsordner.Datei datei(String name, long groesse, Instant geaendert) {
        return new Eingangsordner.Datei(name, groesse, geaendert);
    }

    @Test
    void eine_datei_wird_erst_abgeholt_wenn_sie_fertig_geschrieben_ist() {
        var halb = datei("scan.pdf", 1000, jetzt.minusSeconds(2));
        assertThat(ordner.bereit(List.of(halb), jetzt)).as("gerade erst geschrieben").isEmpty();

        var fertig = datei("scan.pdf", 5000, jetzt.minusSeconds(20));
        assertThat(ordner.bereit(List.of(fertig), jetzt.plusSeconds(30))).as("Größe hat sich noch geändert").isEmpty();
        assertThat(ordner.bereit(List.of(fertig), jetzt.plusSeconds(60))).singleElement()
                .satisfies(s -> assertThat(s.dateien()).extracting(Eingangsordner.Datei::name).containsExactly("scan.pdf"));
    }

    @Test
    void versteckte_und_temporaere_dateien_werden_ignoriert() {
        var dateien = List.of(datei(".~lock", 10, jetzt.minusSeconds(100)), datei("scan.pdf.part", 10, jetzt.minusSeconds(100)),
                datei("x.tmp", 10, jetzt.minusSeconds(100)), datei("Thumbs.db", 10, jetzt.minusSeconds(100)));
        ordner.bereit(dateien, jetzt);
        assertThat(ordner.bereit(dateien, jetzt.plusSeconds(60))).isEmpty();
    }

    @Test
    void zeitlich_zusammenhaengende_bilder_eines_scanvorgangs_bilden_einen_stapel() {
        var dateien = List.of(
                datei("scan_002.jpg", 10, jetzt.minusSeconds(118)),
                datei("scan_001.jpg", 10, jetzt.minusSeconds(120)),
                datei("scan_003.jpg", 10, jetzt.minusSeconds(116)),
                datei("spaeter.pdf", 10, jetzt.minusSeconds(20)));
        ordner.bereit(dateien, jetzt);
        var stapel = ordner.bereit(dateien, jetzt.plusSeconds(60));

        assertThat(stapel).hasSize(2);
        assertThat(stapel.get(0).dateien()).extracting(Eingangsordner.Datei::name)
                .containsExactly("scan_001.jpg", "scan_002.jpg", "scan_003.jpg");
        assertThat(stapel.get(1).dateien()).extracting(Eingangsordner.Datei::name).containsExactly("spaeter.pdf");
    }
}
