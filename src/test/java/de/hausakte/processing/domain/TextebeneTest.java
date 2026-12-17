package de.hausakte.processing.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TextebeneTest {

    @Test
    void pdf_mit_echtem_text_braucht_keine_ocr() {
        assertThat(Textebene.reicht(List.of("Rechnung Nr. 4711 vom 01.12.2026 über 129,00 Euro für Strom", "Seite 2 mit viel Text und Zahlen 1234"))).isTrue();
    }

    @Test
    void gescanntes_pdf_ohne_text_braucht_ocr() {
        assertThat(Textebene.reicht(List.of("", "  \n "))).isFalse();
        assertThat(Textebene.reicht(List.of())).isFalse();
    }

    @Test
    void einzelne_leere_seite_reicht_fuer_ocr() {
        // Eine eingescannte Seite zwischen Textseiten: lieber alles per OCR, damit nichts fehlt
        assertThat(Textebene.reicht(List.of("Viel Text auf Seite eins, mehr als genug Zeichen hier.", ""))).isFalse();
    }
}
