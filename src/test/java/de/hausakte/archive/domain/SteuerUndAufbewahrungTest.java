package de.hausakte.archive.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SteuerUndAufbewahrungTest {

    @Test
    void steuerjahr_ist_das_jahr_im_text_wenn_es_passt_sonst_das_dokumentjahr() {
        assertThat(Steuerjahr.bestimme(LocalDate.of(2026, 2, 20), 2025)).isEqualTo(2025);
        assertThat(Steuerjahr.bestimme(LocalDate.of(2026, 7, 1), 2025)).isEqualTo(2025);
        assertThat(Steuerjahr.bestimme(LocalDate.of(2026, 7, 1), null)).isEqualTo(2026);
        assertThat(Steuerjahr.bestimme(LocalDate.of(2026, 7, 1), 2019)).as("unplausibel weit weg").isEqualTo(2026);
        assertThat(Steuerjahr.bestimme(LocalDate.of(2026, 7, 1), 2027)).as("Zukunft").isEqualTo(2026);
    }

    @Test
    void aufbewahrung_endet_am_jahresende_nach_n_jahren() {
        assertThat(Aufbewahrung.bis(LocalDate.of(2020, 3, 5), 10)).isEqualTo(LocalDate.of(2030, 12, 31));
        assertThat(Aufbewahrung.bis(LocalDate.of(2020, 3, 5), null)).isNull();
    }

    @Test
    void stand_abgelaufen_bald_oder_aufbewahren() {
        var heute = LocalDate.of(2026, 12, 15);
        assertThat(Aufbewahrung.stand(LocalDate.of(2022, 1, 1), 3, heute)).isEqualTo(Aufbewahrung.Stand.DARF_WEG);
        assertThat(Aufbewahrung.stand(LocalDate.of(2024, 5, 1), 2, heute)).isEqualTo(Aufbewahrung.Stand.BALD);
        assertThat(Aufbewahrung.stand(LocalDate.of(2026, 5, 1), 10, heute)).isEqualTo(Aufbewahrung.Stand.AUFBEWAHREN);
        assertThat(Aufbewahrung.stand(LocalDate.of(1990, 5, 1), null, heute)).isEqualTo(Aufbewahrung.Stand.DAUERHAFT);
    }
}
