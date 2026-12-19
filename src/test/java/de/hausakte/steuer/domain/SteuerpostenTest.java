package de.hausakte.steuer.domain;

import de.hausakte.steuer.domain.Steuerposten.Kategorie;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SteuerpostenTest {

    @Test
    void kita_bescheid_ist_kinderbetreuung() {
        assertThat(Steuerposten.kategorien("kita-schule", "Festsetzung der Elternbeiträge für die Kindertagesstätte"))
                .containsExactly(Kategorie.KINDERBETREUUNG);
    }

    @Test
    void nebenkostenabrechnung_hat_haushaltsnahe_und_handwerker() {
        assertThat(Steuerposten.kategorien("wohnen", "Betriebskostenabrechnung 2025 Hausmeister Treppenhausreinigung"))
                .containsExactly(Kategorie.HAUSHALTSNAH, Kategorie.HANDWERKER);
    }

    @Test
    void elterngeld_wird_nicht_gesammelt_steht_in_den_vorausgefuellten_daten() {
        assertThat(Steuerposten.kategorien("behoerde", "Bescheid über Elterngeld für Ihr Kind")).isEmpty();
    }

    @Test
    void arztrechnung_ist_krankheitskosten_befund_nicht() {
        assertThat(Steuerposten.kategorien("gesundheit", "Rechnung nach GOZ Zahnarztpraxis")).containsExactly(Kategorie.KRANKHEIT);
        assertThat(Steuerposten.kategorien("gesundheit", "Befundbericht Röntgen")).isEmpty();
    }

    @Test
    void spende_und_gewerkschaft_unabhaengig_von_der_art() {
        assertThat(Steuerposten.kategorien("sonstiges", "Zuwendungsbestätigung für Geldzuwendungen")).containsExactly(Kategorie.SPENDE);
        assertThat(Steuerposten.kategorien("sonstiges", "ver.di Beitragsbescheinigung 2026")).containsExactly(Kategorie.GEWERKSCHAFT);
    }

    @Test
    void gewoehnliche_rechnung_und_gehalt_sind_nicht_relevant() {
        assertThat(Steuerposten.kategorien("rechnung", "Telekom Rechnung Mobilfunk")).isEmpty();
        assertThat(Steuerposten.kategorien("gehaltsabrechnung", "Lohn- und Gehaltsabrechnung")).isEmpty();
    }

    @Test
    void gesamtbetrag_ohne_sprachmodell() {
        assertThat(Steuerposten.gesamtbetrag("Pos 1 12,00\nGesamtbetrag: 1.234,56 €")).isEqualTo(1_234_56);
        assertThat(Steuerposten.gesamtbetrag("kein Betrag")).isNull();
    }
}
