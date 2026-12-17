package de.hausakte.dubletten.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextvergleichTest {

    static final String BRIEF = """
            Stadtwerke Musterstadt GmbH Postfach 12 34 Herrn Daniel Mustermann Musterweg 5 12345 Musterstadt
            Datum 03.11.2025 Kundennummer 4711 0815 Jahresabrechnung Strom für den Zeitraum 01.10.2024 bis 30.09.2025
            Sehr geehrter Herr Mustermann, anbei erhalten Sie Ihre Jahresabrechnung. Ihr Verbrauch betrug 2.345 kWh.
            Der Abschlag ab Dezember beträgt 78,00 Euro. Das Guthaben von 112,40 Euro überweisen wir auf Ihr Konto.
            Mit freundlichen Grüßen Ihre Stadtwerke Musterstadt""";

    @Test
    void zweimal_gescannt_mit_ocr_fehlern_ist_eine_dublette() {
        String zweiterScan = BRIEF.replace("Musterweg", "Musterwea").replace("Verbrauch", "Verbrauoh").replace("Guthaben", "Gulhaben")
                .replace("Sehr geehrter", "Sehr geehter");
        var v = Textvergleich.vergleiche(BRIEF, zweiterScan);
        assertThat(v.aehnlichkeit()).isGreaterThan(0.6);
        assertThat(v.istDublette()).isTrue();
    }

    @Test
    void gleiche_vorlage_mit_anderen_daten_ist_keine_dublette() {
        String naechstesJahr = BRIEF.replace("03.11.2025", "04.11.2026").replace("01.10.2024", "01.10.2025")
                .replace("30.09.2025", "30.09.2026").replace("2.345", "2.512").replace("78,00", "81,00").replace("112,40", "23,10");
        assertThat(Textvergleich.vergleiche(BRIEF, naechstesJahr).istDublette()).isFalse();
    }

    @Test
    void verschiedene_schreiben_sind_keine_dubletten() {
        String anderes = "Techniker Krankenkasse Bescheinigung über die Mitgliedschaft Herr Daniel Mustermann ist seit 01.01.2020 Mitglied. "
                + "Diese Bescheinigung wurde maschinell erstellt und ist ohne Unterschrift gültig. Mit freundlichen Grüßen";
        var v = Textvergleich.vergleiche(BRIEF, anderes);
        assertThat(v.aehnlichkeit()).isLessThan(0.2);
        assertThat(v.istDublette()).isFalse();
    }

    @Test
    void zu_wenig_text_wird_nicht_verglichen() {
        assertThat(Textvergleich.vergleiche("Hallo Welt", "Hallo Welt").istDublette()).isFalse();
        assertThat(Textvergleich.vergleiche(null, BRIEF).istDublette()).isFalse();
    }

    @Test
    void laengen_vorfilter() {
        assertThat(Textvergleich.laengePasst(1000, 1300)).isTrue();
        assertThat(Textvergleich.laengePasst(1000, 2000)).isFalse();
    }
}
