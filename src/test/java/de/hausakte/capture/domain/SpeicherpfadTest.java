package de.hausakte.capture.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.shared.Dateiformat;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SpeicherpfadTest {

    final DokumentId id = new DokumentId(UUID.fromString("11111111-2222-3333-4444-555555555555"));

    @Test
    void originale_liegen_nach_jahr_und_monat() {
        var pfad = Speicherpfad.fuerOriginal(id, 1, Dateiformat.JPG, Instant.parse("2026-12-15T08:00:00Z"));
        assertThat(pfad.relativ()).isEqualTo("originals/2026/12/11111111-2222-3333-4444-555555555555-1.jpg");
    }

    @Test
    void monat_richtet_sich_nach_deutscher_zeit() {
        var pfad = Speicherpfad.fuerOriginal(id, 2, Dateiformat.PDF, Instant.parse("2026-12-31T23:30:00Z"));
        assertThat(pfad.relativ()).startsWith("originals/2027/01/").endsWith("-2.pdf");
    }
}
