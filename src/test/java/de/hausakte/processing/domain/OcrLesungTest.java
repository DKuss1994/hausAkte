package de.hausakte.processing.domain;

import de.hausakte.processing.Wort;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OcrLesungTest {

    // Ausschnitt aus "tesseract bild out tsv": level page_num block_num par_num line_num word_num left top width height conf text
    static final String TSV = """
            level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext
            1\t1\t0\t0\t0\t0\t0\t0\t2480\t3508\t-1\t
            4\t1\t1\t1\t1\t0\t120\t400\t900\t40\t-1\t
            5\t1\t1\t1\t1\t1\t120\t400\t420\t40\t96.5\tDienstplanauskunft
            5\t1\t1\t1\t1\t2\t560\t400\t60\t40\t91.0\tfür
            5\t1\t1\t1\t2\t1\t120\t460\t100\t38\t88.25\t04.12
            5\t1\t1\t1\t2\t2\t240\t460\t200\t38\t52.0\t19:00-06:30
            5\t1\t2\t1\t1\t1\t120\t900\t80\t38\t95.0\tSeite
            5\t1\t2\t1\t1\t2\t210\t900\t30\t38\t0\t\s
            """;

    @Test
    void liest_woerter_mit_position_und_konfidenz() {
        var lesung = OcrLesung.ausTsv("normalisiert", 6, TSV);
        assertThat(lesung.woerter()).hasSize(5);
        var erstes = lesung.woerter().getFirst();
        assertThat(erstes.text()).isEqualTo("Dienstplanauskunft");
        assertThat(erstes.konfidenz()).isEqualTo(96.5);
        assertThat(erstes.links()).isEqualTo(120);
        assertThat(erstes.oben()).isEqualTo(400);
        assertThat(erstes.breite()).isEqualTo(420);
        assertThat(erstes.hoehe()).isEqualTo(40);
    }

    @Test
    void setzt_text_zeilenweise_zusammen() {
        assertThat(OcrLesung.ausTsv("x", 6, TSV).text())
                .isEqualTo("Dienstplanauskunft für\n04.12 19:00-06:30\n\nSeite");
    }

    @Test
    void mittlere_konfidenz_gewichtet_nach_zeichen() {
        var lesung = OcrLesung.ausTsv("x", 3, List.of(
                new Wort("aaaa", 100, 0, 0, 1, 1, 1, 1, 1), new Wort("b", 0, 0, 0, 1, 1, 1, 1, 2)));
        assertThat(lesung.mittlereKonfidenz()).isEqualTo(80.0);
    }

    @Test
    void beste_lesung_hat_die_meisten_sicher_erkannten_zeichen() {
        var wenigAberSicher = OcrLesung.ausTsv("sw", 3, List.of(new Wort("ab", 99, 0, 0, 1, 1, 1, 1, 1)));
        var vielUndSicher = OcrLesung.ausTsv("normalisiert", 6, List.of(
                new Wort("Dienstplan", 95, 0, 0, 1, 1, 1, 1, 1), new Wort("Dezember", 90, 0, 0, 1, 1, 1, 1, 2)));
        var vielAberMuell = OcrLesung.ausTsv("kontrast", 3, List.of(new Wort("xxxxxxxxxxxxxxxxxxxx", 20, 0, 0, 1, 1, 1, 1, 1)));

        assertThat(OcrLesung.beste(List.of(wenigAberSicher, vielUndSicher, vielAberMuell))).isSameAs(vielUndSicher);
    }

    @Test
    void leere_lesung_hat_konfidenz_null() {
        var leer = OcrLesung.ausTsv("x", 3, List.of());
        assertThat(leer.mittlereKonfidenz()).isZero();
        assertThat(leer.text()).isEmpty();
    }

    static Wort wort(String text, double konfidenz, int links, int oben, int zeile) {
        return new Wort(text, konfidenz, links, oben, 10 * text.length(), 30, 1, 1, zeile);
    }

    @Test
    void kombination_nimmt_je_zeile_die_sicherste_lesung() {
        // Variante A liest Zeile 1 gut und Zeile 2 schlecht, Variante B umgekehrt
        var a = OcrLesung.ausTsv("normalisiert", 3, List.of(
                wort("Gesamtbrutto", 95, 100, 100, 1), wort("2.384,34", 93, 400, 100, 1),
                wort("Netto", 40, 100, 200, 2), wort("1.7S7,O7", 35, 400, 200, 2)));
        var b = OcrLesung.ausTsv("kontrast", 6, List.of(
                wort("Gesamtbrutt0", 50, 100, 102, 1), wort("2.3B4,34", 45, 400, 102, 1),
                wort("Netto", 94, 100, 198, 2), wort("1.757,07", 92, 400, 198, 2)));

        var kombiniert = OcrLesung.kombiniert(List.of(a, b));

        assertThat(kombiniert.text()).isEqualTo("Gesamtbrutto 2.384,34\nNetto 1.757,07");
        assertThat(kombiniert.variante()).isEqualTo("kombiniert");
    }

    @Test
    void kombination_verdoppelt_keine_zeilen_und_behaelt_die_reihenfolge() {
        var a = OcrLesung.ausTsv("a", 3, List.of(wort("unten", 90, 100, 500, 2), wort("oben", 90, 100, 100, 1)));
        var b = OcrLesung.ausTsv("b", 3, List.of(wort("oben", 80, 100, 101, 1), wort("mitte", 85, 100, 300, 2)));

        assertThat(OcrLesung.kombiniert(List.of(a, b)).text()).isEqualTo("oben\nmitte\nunten");
    }

    @Test
    void zeilen_nebeneinander_in_spalten_bleiben_beide_erhalten() {
        var a = OcrLesung.ausTsv("a", 4, List.of(wort("Datum", 90, 100, 100, 1)));
        var b = OcrLesung.ausTsv("b", 4, List.of(wort("Betrag", 90, 1500, 100, 1)));

        assertThat(OcrLesung.kombiniert(List.of(a, b)).text()).isEqualTo("Datum Betrag");
    }
}
