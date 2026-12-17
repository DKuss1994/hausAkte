package de.hausakte.classification.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SeitenfolgeTest {

    @Test
    void seite_1_von_2_und_seite_2_von_2_mit_gleichem_aktenzeichen_gehoeren_zusammen() {
        var urteil = Seitenfolge.pruefe(
                "Stadt Musterstadt Bürgeramt Aktenzeichen: AZ-4711 Sehr geehrter Herr Mustermann, … Seite 1 von 2",
                "Aktenzeichen: AZ-4711 weitere Hinweise zum Bescheid … Mit freundlichen Grüßen Seite 2 von 2", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.ZUSAMMEN);
        assertThat(urteil.gruende()).anyMatch(g -> g.contains("Seite 2")).anyMatch(g -> g.contains("AZ-4711"));
    }

    @Test
    void folgeseite_ohne_briefkopf_mit_seitenzahl_gehoert_dazu() {
        var urteil = Seitenfolge.pruefe(
                "Münster, 08.04.2026 Sehr geehrte Frau Mustermann, wir freuen uns Ihnen mitzuteilen …",
                "- 2 - Die Leistungen im Einzelnen: … Mit freundlichen Grüßen", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.ZUSAMMEN);
    }

    @Test
    void neue_erste_seite_beginnt_ein_neues_dokument() {
        var urteil = Seitenfolge.pruefe("Brief A Seite 2 von 2", "Neuer Brief Seite 1 von 3", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.GETRENNT);
    }

    @Test
    void verschiedene_dokumentarten_sind_getrennt() {
        var urteil = Seitenfolge.pruefe("Lohn- und Gehaltsabrechnung 02.2026", "Dienstplanauskunft für Mustermann, Daniel",
                "gehaltsabrechnung", "dienstplan");
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.GETRENNT);
    }

    @Test
    void ohne_jeden_hinweis_bleiben_fotos_getrennt() {
        // z. B. zwei Werbeblätter desselben Absenders – nie still zusammenführen
        var urteil = Seitenfolge.pruefe("flaschenpost Starte jetzt mit 30 € Rabatt", "flaschenpost Neue Angebote im Mai", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.GETRENNT);
    }

    @Test
    void nur_ein_schwacher_hinweis_fuehrt_zur_rueckfrage() {
        var urteil = Seitenfolge.pruefe("Kundennummer 123D456789 Ihre Bestellung", "Kundennummer 123D456789 Liefertermine", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.UNSICHER);
    }

    @Test
    void seitenzahl_widerspricht_der_reihenfolge() {
        var urteil = Seitenfolge.pruefe("Seite 1 von 3", "Seite 3 von 3", null, null);
        assertThat(urteil.stufe()).isEqualTo(Seitenfolge.Stufe.UNSICHER); // Seite 2 fehlt oder ist falsch sortiert
    }

    @Test
    void erkennt_seitenzahlen_in_verschiedenen_schreibweisen() {
        assertThat(Seitenfolge.seitenzahl("Seite 2 von 3")).contains(2);
        assertThat(Seitenfolge.seitenzahl("Seite 2/3")).contains(2);
        assertThat(Seitenfolge.seitenzahl("Blatt 4")).contains(4);
        assertThat(Seitenfolge.seitenzahl("… Text\n- 2 -\n")).contains(2);
        assertThat(Seitenfolge.seitenzahl("Betrag 2 - 3 Euro")).isEmpty();
        assertThat(Seitenfolge.seitenzahl("Seite 1/1")).contains(1);
    }
}
