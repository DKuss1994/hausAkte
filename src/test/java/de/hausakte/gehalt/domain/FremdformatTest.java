package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** Abrechnungen anderer Arbeitgeber/Lohnprogramme: nur Eckdaten (Monat, Brutto, Netto, Auszahlung), keine Tarifprüfung. */
class FremdformatTest {

    static Abrechnung lies(String text) {
        return AbrechnungsLeser.lies(text).geprueft(Tarif.NRW_SICHERHEIT);
    }

    @Test
    void bank_verdienstabrechnung_mit_monat_als_mm_jj() {
        var a = lies("""
                Beispielbank Verdienstabrechnung
                Sorgfältig aufbewahren! Gilt als Verdienstbescheinigung
                N Abrechnung Ter= Zahlungs- Bezahlte Urlaub
                12345 Musterstadt Monat Jahr Nr. min monat Tage
                08.16/1 20,0
                Gesamtbrutto 699 1 i 1 66000 * -: 66000.
                Netto 899 ! | | 52453 x | 0
                Überweisung 967 | | | 48653 x |
                Gesamtbrutto EBV 700 \\ - | | ; i 660,00 |
                Netto EBV 900 ; ; a 524,53
                """);
        assertThat(a.monat()).isEqualTo(YearMonth.of(2016, 8));
        assertThat(a.brutto()).isEqualTo(Geldbetrag.aus("660,00"));
        assertThat(a.netto()).isEqualTo(Geldbetrag.aus("524,53"));
        assertThat(a.befunde()).isEmpty();
        assertThat(a.hinweise()).anyMatch(h -> h.contains("Anderes Abrechnungsformat"));
        assertThat(a.istSicher()).isTrue();
    }

    @Test
    void lohnprogramm_mit_zeitraum() {
        var a = lies("""
                Bei Rückfragen wenden Sie sich bitte an LOHN-/GEHALTSABRECHNUNG 01.06.-30.06.2016
                Steuerpfl. Brutto bei 30 Steuertagen 244,40 59
                ; Gesamt-Brutto 265,40 64
                Netto-Verdienst 265,40 64
                Auszahlungs-Betrag | 265,40 64
                """);
        assertThat(a.monat()).isEqualTo(YearMonth.of(2016, 6));
        assertThat(a.brutto()).isEqualTo(Geldbetrag.aus("265,40"));
        assertThat(a.netto()).isEqualTo(Geldbetrag.aus("265,40"));
        assertThat(a.auszahlung()).isEqualTo(Geldbetrag.aus("265,40"));
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void entgeltabrechnung_mit_monatsnamen() {
        var a = lies("""
                Entgeltabrechnung für Januar 2019 01/19 Datum 21.01.2019 Seite
                . Gesamtbrutto (EBeschV) 1.160,00 1.160,00
                Steuer-Brutto, lfd. 1.160,00 1.160,00
                1000 Gehalt 1.120,00 * *
                Nettoentgelt 901,12
                """);
        assertThat(a.monat()).isEqualTo(YearMonth.of(2019, 1));
        assertThat(a.brutto()).isEqualTo(Geldbetrag.aus("1.160,00"));
        assertThat(a.netto()).isEqualTo(Geldbetrag.aus("901,12"));
        assertThat(a.positionen()).as("fremdes Layout: keine Lohnarten").isEmpty();
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void ohne_brutto_bleibt_es_auffaellig() {
        var a = lies("""
                Verdienstabrechnung Seite 2
                11.16/1 30,0
                KV-Brutto RV-Brutto AV-Brutto
                """);
        assertThat(a.befunde()).anyMatch(b -> b.contains("Brutto"));
        assertThat(a.istSicher()).isFalse();
    }
}
