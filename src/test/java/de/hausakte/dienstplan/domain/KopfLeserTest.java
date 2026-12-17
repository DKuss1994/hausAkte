package de.hausakte.dienstplan.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class KopfLeserTest {

    static final String DEZEMBER = """
            Herr
            Mustermann, Daniel
            Dienstplanauskunft für Mustermann, Daniel [999] 01.12.2026 - 31.12.2026
            Datum Von - Bis Std. Auftrag / Dienst Anschrift Tätigkeit
            04.12 Fr 19:00 - 06:30 10:30 NORD Leitstelle NSL
            Gesamtzeit: 126.45 Arbeitstage: 13
            Gesamtzeit Industrie: 126,75
            16.11.2026 11:38:15 - Pascal Held Vorläufig / Änderungen vorbehalten Seite 1/1
            """;

    static final String FEBRUAR = """
            Dienstplanauskunft für Mustermann, Daniel [999]
            01.02 So 0500-1430 0930 NORD Leitstelle 2025 \\ Tagschicht 2 Früh
            Gesamtzeit: 100.30 Industrie: 97,75 Arbeitstage: 10
            Vorläufig / Änderungen vorbehalten Seite 1/1
            27.01.2026 10:49:23 - nsl
            """;

    @Test
    void liest_name_nummer_und_zeitraum() {
        var kopf = KopfLeser.lies(DEZEMBER);
        assertThat(kopf.name()).isEqualTo("Mustermann, Daniel");
        assertThat(kopf.planNr()).isEqualTo("999");
        assertThat(kopf.von()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(kopf.bis()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void liest_kontrollsummen_aus_der_fusszeile() {
        var kopf = KopfLeser.lies(DEZEMBER);
        assertThat(kopf.gesamtzeitMinuten()).isEqualTo(126 * 60 + 45);
        assertThat(kopf.industrie()).isEqualByComparingTo("126.75");
        assertThat(kopf.arbeitstage()).isEqualTo(13);
    }

    @Test
    void erkennt_vorlaeufig_und_druckdatum() {
        var kopf = KopfLeser.lies(FEBRUAR);
        assertThat(kopf.vorlaeufig()).isTrue();
        assertThat(kopf.erstelltAm()).isEqualTo(LocalDate.of(2026, 1, 27));
        assertThat(kopf.gesamtzeitMinuten()).isEqualTo(100 * 60 + 30);
        assertThat(kopf.industrie()).isEqualByComparingTo("97.75");
        assertThat(kopf.arbeitstage()).isEqualTo(10);
    }

    @Test
    void ohne_zeitraum_bleibt_er_leer() {
        var kopf = KopfLeser.lies(FEBRUAR);
        assertThat(kopf.von()).isNull();
        assertThat(kopf.bis()).isNull();
    }

    @Test
    void erkennt_ob_ein_text_ein_dienstplan_ist() {
        assertThat(KopfLeser.istDienstplan(DEZEMBER)).isTrue();
        assertThat(KopfLeser.istDienstplan("Dienstplanauskunlt für Mustermann")).as("Tippfehler der OCR").isTrue();
        assertThat(KopfLeser.istDienstplan("Lohn- und Gehaltsabrechnung 02.2026")).isFalse();
    }
}
