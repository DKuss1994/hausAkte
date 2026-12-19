package de.hausakte.steuer.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

public class BescheidLeserTest {

    /** Nachgebaut nach einem gescannten Bescheid (Werte erfunden, OCR-Störungen absichtlich). */
    public static final String BESCHEID = """
            Finanzamt Musterstadt                                   12.03.2027
            Bescheid ; 6
            17 POST a für 2026 über 3
            N Einkommensteuer und Solidaritätszuschlag
            Festsetzung
            Der Bescheid ist nach § 165 AO teilweise vorläufig.
            .Festgesetzt werden ; A 5.120,00 | 12,30 5a
            Abzug vom Lohn —4.000,00
            + | demnach zu viel gezahlt ; 1.020,50 0,00 1.020,50
            Einkommen / zu versteuerndes_ Einkommen. 41.250

            Erläuterungen N |
            Die Ergebnisse der Bearbeitung habe ich zur elektronischen Übermittlung bereitgestellt.

            Sie (Ehemann) haben Werbungskosten zu Ihren Einnahmen aus nichtselbständiger Arbeit (Arbeitslohn)
            angegeben. Da der Pauschbetrag für Werbungskosten höher ist als die von Ihnen angegebenen Werbungskosten,
            habe ich diesen von Ihren Einnahmen abgezogen.

            Die Aufwendungen für das Arbeitszimmer konnten nicht berücksichtigt werden, da die Voraussetzungen fehlen.

            Die Festsetzung ist hinsichtlich mehrerer Punkte vorläufig, weil Verfahren beim Bundesverfassungsgericht anhängig sind.

            Bitte bewahren Sie diesen Bescheid sorgfältig auf, er wird für spätere Anträge noch benötigt.

            Rechtsbehelfsbelehrung
            Bescheid für 2026 über Einkommensteuer und Solidaritätszuschlag vom 12.03.2027
            Die Frist für die Einlegung eines Einspruchs beträgt einen Monat.
            """;

    @Test
    void liest_festsetzung_erstattung_und_erlaeuterungen() {
        var b = BescheidLeser.lies(BESCHEID).orElseThrow();
        assertThat(b.jahr()).isEqualTo(2026);
        assertThat(b.datum()).isEqualTo(LocalDate.of(2027, 3, 12));
        assertThat(b.einkommensteuer()).isEqualTo(5_120_00);
        assertThat(b.soli()).isEqualTo(12_30);
        assertThat(b.erstattung()).isEqualTo(1_020_50);
        assertThat(b.zvE()).isEqualTo(41_250_00);
        assertThat(b.vorlaeufig()).isTrue();
        assertThat(b.hinweise()).extracting(BescheidLeser.Hinweis::art).containsExactly(
                BescheidLeser.Art.KEINE_WIRKUNG, BescheidLeser.Art.ABWEICHUNG, BescheidLeser.Art.INFO, BescheidLeser.Art.INFO);
        assertThat(b.hinweise().get(1).text()).startsWith("Die Aufwendungen für das Arbeitszimmer");
    }

    @Test
    void nachzahlung_ist_negativ() {
        var b = BescheidLeser.lies(BESCHEID.replace("demnach zu viel gezahlt ; 1.020,50 0,00 1.020,50", "noch zu zahlen 300,00 0,00 300,00")
                .replace("Erläuterungen", "Hinweis")).orElseThrow();
        assertThat(b.erstattung()).isEqualTo(-300_00);
        assertThat(b.hinweise()).isEmpty();
    }

    @Test
    void ohne_vom_datum_gilt_das_datum_im_kopf() {
        var b = BescheidLeser.lies(BESCHEID.replace("vom 12.03.2027", "")).orElseThrow();
        assertThat(b.datum()).isEqualTo(LocalDate.of(2027, 3, 12));
    }

    @Test
    void andere_briefe_sind_kein_bescheid() {
        assertThat(BescheidLeser.lies("Erinnerung an die Abgabe der Steuererklärung")).isEmpty();
        assertThat(BescheidLeser.lies(null)).isEmpty();
    }

    @Test
    void einspruchsfrist_vierter_tag_und_wochenende() {
        // Mi 15.07.2026 + 4 = So 19.07. → Bekanntgabe Mo 20.07. → Frist Do 20.08.2026
        assertThat(BescheidLeser.einspruchsfrist(LocalDate.of(2026, 7, 15))).isEqualTo(LocalDate.of(2026, 8, 20));
        // Mo 02.03.2026 + 4 = Fr 06.03. → Fristende Mo 06.04.2026
        assertThat(BescheidLeser.einspruchsfrist(LocalDate.of(2026, 3, 2))).isEqualTo(LocalDate.of(2026, 4, 6));
        // Fristende fällt auf Samstag → Montag: Bekanntgabe Mi 07.10.2026 → Sa 07.11. → Mo 09.11.2026
        assertThat(BescheidLeser.einspruchsfrist(LocalDate.of(2026, 10, 3))).isEqualTo(LocalDate.of(2026, 11, 9));
    }

    @Test
    void ocr_stoerzeichen_werden_entfernt() {
        assertThat(BescheidLeser.bereinigen("„Sie haben ; Werbungskosten\n angegeben .")).isEqualTo("Sie haben Werbungskosten angegeben.");
    }
}
