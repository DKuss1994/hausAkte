package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeldUndFeiertageTest {

    @Test
    void geldbetrag_liest_und_schreibt_deutsche_zahlen() {
        assertThat(Geldbetrag.aus("2.384,34")).isEqualTo(Geldbetrag.cent(238434));
        assertThat(Geldbetrag.aus("-627,27")).isEqualTo(Geldbetrag.cent(-62727));
        assertThat(Geldbetrag.aus("823.86").cent()).as("OCR liest Komma als Punkt").isEqualTo(82386);
        assertThat(Geldbetrag.cent(238434).anzeige()).isEqualTo("2.384,34 €");
        assertThat(Geldbetrag.cent(238434).minus(Geldbetrag.cent(62727))).isEqualTo(Geldbetrag.cent(175707));
        assertThatThrownBy(() -> Geldbetrag.aus("12a,00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void geldbetrag_rechnet_kaufmaennisch_gerundet() {
        assertThat(Geldbetrag.ausStundenMalSatz("9,50", "17,91", 50)).isEqualTo(Geldbetrag.aus("85,07"));
        assertThat(Geldbetrag.ausStundenMalSatz("38,40", "17,91", 100)).isEqualTo(Geldbetrag.aus("687,74"));
        assertThat(Geldbetrag.aus("17,91").ungefaehrGleich(Geldbetrag.aus("17,92"))).isTrue();
        assertThat(Geldbetrag.aus("17,91").ungefaehrGleich(Geldbetrag.aus("17,95"))).isFalse();
    }

    @Test
    void feiertage_nrw_werden_lokal_berechnet() {
        var f2026 = FeiertageNrw.imJahr(2026);
        assertThat(f2026).containsKeys(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 3), LocalDate.of(2026, 4, 5),
                LocalDate.of(2026, 4, 6), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 14), LocalDate.of(2026, 5, 24),
                LocalDate.of(2026, 5, 25), LocalDate.of(2026, 6, 4), LocalDate.of(2026, 10, 3), LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26));
        assertThat(f2026.get(LocalDate.of(2026, 4, 5))).isEqualTo("Ostersonntag");
        assertThat(f2026).doesNotContainKey(LocalDate.of(2026, 2, 16)); // Rosenmontag ist kein Feiertag
    }
}
