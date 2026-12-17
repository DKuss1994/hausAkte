package de.hausakte.archive.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ExportnamenTest {

    @Test
    void unerlaubte_zeichen_werden_ersetzt_und_lange_namen_gekuerzt() {
        assertThat(Exportnamen.sicher("Rechnung 12/2026: \"Strom\"?")).isEqualTo("Rechnung 12_2026_ _Strom__");
        assertThat(Exportnamen.sicher("x".repeat(200))).hasSize(80);
        assertThat(Exportnamen.sicher("  ")).isEqualTo("_");
        assertThat(Exportnamen.sicher("..")).isEqualTo("_");
    }

    @Test
    void doppelte_namen_bekommen_eine_nummer() {
        var namen = new Exportnamen();
        assertThat(namen.datei(java.util.List.of("Daniel", "Arbeit"), LocalDate.of(2026, 12, 1), "Plan", ".pdf"))
                .isEqualTo("Daniel/Arbeit/2026-12-01 Plan.pdf");
        assertThat(namen.datei(java.util.List.of("Daniel", "Arbeit"), LocalDate.of(2026, 12, 1), "Plan", ".pdf"))
                .isEqualTo("Daniel/Arbeit/2026-12-01 Plan (2).pdf");
        assertThat(namen.datei(java.util.List.of(), LocalDate.of(2026, 12, 1), "a/b", ".jpg")).isEqualTo("2026-12-01 a_b.jpg");
    }

    @Test
    void endung_aus_dateiname() {
        assertThat(Exportnamen.endung("daten/x/ocr.pdf")).isEqualTo(".pdf");
        assertThat(Exportnamen.endung("ohne")).isEmpty();
    }
}
