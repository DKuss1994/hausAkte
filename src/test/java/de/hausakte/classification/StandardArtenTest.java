package de.hausakte.classification;

import de.hausakte.classification.domain.ArtErkennung;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Die mitgelieferten Dokumentarten (profile/dokumentarten.yaml) an typischen Formulierungen. */
class StandardArtenTest {

    String art(String text) throws Exception {
        return ArtErkennung.bewerte(text, ErkennungGoldenIT.standardArten()).beste().art();
    }

    @Test
    void renteninformation_und_zusatzversorgung_sind_rente() throws Exception {
        assertThat(art("Deutsche Rentenversicherung Westfalen  Renteninformation 2026  Versicherungsnummer 12 345678 K 012")).isEqualTo("rente");
        assertThat(art("KZVK Kirchliche Zusatzversorgungskasse Rheinland-Westfalen  Mitteilung über Ihre Betriebsrente")).isEqualTo("rente");
        assertThat(art("Deutsche Rentenversicherung Bund  Kontenklärung  Bitte senden Sie uns den Versicherungsverlauf")).isEqualTo("rente");
    }

    @Test
    void gehaltsabrechnung_mit_rentenbeitrag_bleibt_gehaltsabrechnung() throws Exception {
        assertThat(art("Lohn- und Gehaltsabrechnung 11.2026  Gesamtbrutto 2.384,34  Rentenversicherung 218,17  Zusatzversorgung 40,00  "
                + "Nettoverdienst 1.757,07")).isEqualTo("gehaltsabrechnung");
    }

    @Test
    void lohnsteuerbescheinigung_mit_rentenbeitraegen_bleibt_lohnsteuerbescheinigung() throws Exception {
        assertThat(art("Ausdruck der elektronischen Lohnsteuerbescheinigung für 2025  Arbeitgeberanteil zur gesetzlichen Rentenversicherung"))
                .isEqualTo("lohnsteuerbescheinigung");
    }
}
