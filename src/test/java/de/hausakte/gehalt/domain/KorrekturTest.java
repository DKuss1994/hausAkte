package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KorrekturTest {

    static Abrechnung verlesen() {
        // OCR hat Stunden 9,50 als 9,80, 85,07 als 65,07 und das Netto falsch gelesen (nicht automatisch berichtigbar)
        return AbrechnungTest.lies(AbrechnungTest.FEBRUAR.replace("9,50 17,91 50,000 85,07", "9,80 17,91 50,000 65,07")
                .replace("NETTOVERDIENST: 1.757,07", "NETTOVERDIENST: 1.767,07"));
    }

    @Test
    void korrigierte_werte_werden_neu_geprueft() {
        var a = verlesen();
        assertThat(a.istSicher()).isFalse();

        var k = Korrektur.ausFormular(Map.of("stunden.4", "9,50", "betrag.4", "85,07", "netto", "1.757,07"));
        var neu = a.korrigiert(k, Tarif.NRW_SICHERHEIT);

        assertThat(neu.positionen().get(4).betrag()).isEqualTo(Geldbetrag.aus("85,07"));
        assertThat(neu.netto()).isEqualTo(Geldbetrag.aus("1.757,07"));
        assertThat(neu.befunde()).isEmpty();
        assertThat(neu.istSicher()).isTrue();
    }

    @Test
    void leere_felder_aendern_nichts() {
        var a = verlesen();
        var neu = a.korrigiert(Korrektur.ausFormular(Map.of("betrag.4", " ", "monat", "")), Tarif.NRW_SICHERHEIT);
        assertThat(neu.positionen().get(4).betrag()).isEqualTo(Geldbetrag.aus("65,07"));
        assertThat(neu.befunde()).isNotEmpty();
        assertThat(Korrektur.ausFormular(Map.of()).istLeer()).isTrue();
    }

    @Test
    void monat_stunden_und_summen_lassen_sich_korrigieren() {
        var k = Korrektur.ausFormular(Map.of("monat", "03.2026", "stunden.0", "46,5", "brutto", "2.393,30", "abzuege", "627,27",
                "auszahlung", "1.757,07"));
        var neu = verlesen().korrigiert(k, Tarif.NRW_SICHERHEIT);
        assertThat(neu.monat()).isEqualTo(YearMonth.of(2026, 3));
        assertThat(neu.positionen().getFirst().stunden()).isEqualByComparingTo("46.5");
        assertThat(neu.brutto()).isEqualTo(Geldbetrag.aus("2.393,30"));
    }

    @Test
    void unlesbare_eingaben_werden_abgelehnt() {
        assertThatThrownBy(() -> Korrektur.ausFormular(Map.of("betrag.1", "zwölf"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("zwölf");
        assertThatThrownBy(() -> Korrektur.ausFormular(Map.of("monat", "13.2026"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void korrektur_fuer_nicht_vorhandene_zeile_wird_ignoriert() {
        var neu = verlesen().korrigiert(Korrektur.ausFormular(Map.of("betrag.99", "1,00")), Tarif.NRW_SICHERHEIT);
        assertThat(neu.positionen()).hasSize(6);
    }
}
