package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Typische Lesefehler aus Druckerscans echter Abrechnungen (Zahlen verändert). */
class LesefehlerTest {

    static String abrechnung(String zeilen, String brutto, String abzuege, String netto) {
        return """
                Lohn- und Gehaltsabrechnung 06.2025
                Beispiel Sicherheit GmbH
                %s
                GESAMTBRUTTO: %s 9.999,99
                Summe gesetzlicher Abzüge -%s
                NETTOVERDIENST: %s 7.777,77
                ZAHLBETRAG: %s
                """.formatted(zeilen, brutto, abzuege, netto, netto);
    }

    static Abrechnung lies(String text) {
        return AbrechnungsLeser.lies(text).geprueft(Tarif.NRW_SICHERHEIT);
    }

    @Test
    void stoerzeichen_vor_der_lohnart_und_fehlende_lohnart_nummer() {
        var a = lies(abrechnung("""
                2000 Zeitlohn 10,00 17,30 173,00 * * *
                K 2601 Zeitlohn 1,00 17,30 17,30 * * *
                Be 2301 Zuschlag 10% st/svfrei 10,00 17,30 10,000 17,30 *
                ze Zuschlag 100% st/svfrei 2,00 17,30 100,000 34,60""", "242,20", "0,00", "242,20"));
        assertThat(a.positionen()).extracting(Position::lohnart).containsExactly("2000", "2601", "2301", "");
        assertThat(a.positionen().get(3).zuschlagProzent()).isEqualTo(100);
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void doppelpunkt_in_stunden_punkte_hinter_zahlen_und_betrag_ohne_komma() {
        var a = lies(abrechnung("""
                2000 Zeitlohn 10,00 17,30 173,00 * =
                2301 Zuschlag 10% stsvfrei 22,00 18,85. 10,000 4147.”
                2307 Zuschlag 50% stsvfrei 8,00 17,30. 50,000 69,20 *
                2308 Zuschlag 100% st/svfrei 11:02 18,85 100,000 207,73 ” |""", "491,40", "0,00", "491,40"));
        assertThat(a.positionen()).hasSize(4);
        assertThat(a.positionen().get(1).betrag()).isEqualTo(Geldbetrag.aus("41,47"));
        assertThat(a.positionen().get(3).stunden()).isEqualByComparingTo("11.02");
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void einzelne_falsch_gelesene_ziffer_wird_ueber_das_brutto_berichtigt() {
        var a = lies(abrechnung("""
                2000 Zeitlohn 192,00 17,30 9.321,60 * * *
                2307 Zuschlag 50% st/svfrei 30,54 17,91 50,000 2.713,49 *""", "3.595,09", "0,00", "3.595,09"));
        assertThat(a.positionen().get(0).betrag()).isEqualTo(Geldbetrag.aus("3.321,60"));
        assertThat(a.positionen().get(1).betrag()).isEqualTo(Geldbetrag.aus("273,49"));
        assertThat(a.befunde()).isEmpty();
        assertThat(a.hinweise()).anyMatch(h -> h.contains("9.321,60") && h.contains("3.321,60"));
        assertThat(a.istSicher()).isTrue();
    }

    @Test
    void ohne_passendes_brutto_wird_nichts_berichtigt() {
        var a = lies(abrechnung("2000 Zeitlohn 192,00 17,30 9.321,60 * * *", "9.321,60", "0,00", "9.321,60"));
        assertThat(a.positionen().getFirst().betrag()).isEqualTo(Geldbetrag.aus("9.321,60"));
        assertThat(a.befunde()).anyMatch(b -> b.contains("gelesen 9.321,60"));
    }

    @Test
    void verlesene_einzelabzuege_zaehlen_nicht_wenn_brutto_minus_summe_das_netto_ergibt() {
        var a = lies("""
                Lohn- und Gehaltsabrechnung 02.2025
                2020 Urlaubsentgelt,DS d.l. 3 Mon. 7,15 17,95 128,34 * * *
                GESAMTBRUTTO: 128,34 3.238,96
                Lohnsteuer 251,43 315,07
                Summe gesetzlicher Abzüge -26,86
                NETTOVERDIENST: 101,48 2.339,84
                ZAHLBETRAG: 101,48
                """);
        assertThat(a.befunde()).isEmpty();
        assertThat(a.hinweise()).anyMatch(h -> h.contains("Einzelne Abzüge"));
    }

    @Test
    void punkte_hinter_stunden_strich_vor_dem_satz_und_pauschale_ohne_stunden() {
        var a = lies(abrechnung("""
                2000 Zeitlohn 10,00 - 18,85 188,50 * * *
                2601 Zeitlohn 12,00... 18,85 226,20.* * *
                3019 Prämie (EBZ) Umlagepfl. 100,00 * * * ;""", "514,70", "0,00", "514,70"));
        assertThat(a.positionen()).extracting(Position::lohnart).containsExactly("2000", "2601", "3019");
        assertThat(a.positionen().get(2).betrag()).isEqualTo(Geldbetrag.aus("100,00"));
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void verlesener_satz_einer_zuschlagszeile_kommt_vom_zeitlohn() {
        var a = lies(abrechnung("""
                2000 Zeitlohn 10,00 18,85 188,50 * * *
                2301 Zuschlag 10% st/svfrei 42,00 17180 10,000 79,17”""", "267,67", "0,00", "267,67"));
        assertThat(a.positionen().get(1).satz()).isEqualTo(Geldbetrag.aus("18,85"));
        assertThat(a.befunde()).isEmpty();
    }

    @Test
    void ohne_lohnarten_nur_eckdaten() {
        var a = lies("""
                Lohn- und Gehaltsabrechnung 03.2025
                GESAMTBRUTTO: 3.238,96
                NETTOVERDIENST: 2.339,23
                Lohnsteuer 100,00
                ZAHLBETRAG: 0,00
                """);
        assertThat(a.befunde()).isEmpty();
        assertThat(a.hinweise()).isNotEmpty();
    }
}
