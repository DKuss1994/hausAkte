package de.hausakte.steuer.domain;

import org.junit.jupiter.api.Test;

import static de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser.Feld.*;
import static org.assertj.core.api.Assertions.assertThat;

class LohnsteuerbescheinigungLeserTest {

    /** Nachgebaut nach echten OCR-Ausgaben (Beträge erfunden). */
    static final String MIT_STRICHEN = """
            Ausdruck der elektronischen Lohnsteuerbescheinigung für 2025
            1. Bescheinigungszeitraum 01.01. - 31.12.
            EUR Ct
            . Bruttoarbeitslohn einschließl. Sachbezüge 24.885 | 14
            Einbehaltene Lohnsteuer von 3. ; 2531| 73
            Einbehaltener Solidaritätszuschlag von 3. 0| 00
            Einbeh. Kirchensteuer des Arbeitnehmers von 3. | 0| 00
            15. Leistungen, die dem Progressionsvorbehalt
            unterliegen (z. B. Lohnersatzleistungen) 1.200 | 50
            21. Steuerfreie Arbeitgeberleistungen
            bei doppelter Haushaltsführung 0| 00
            22. Arbeitgeber- | a) zur gesetzl. Rentenversicherung 2.314 | 34
            23. Arbeitnehmer- | a) zur gesetzl. Rentenversicherung | 2.314 | 34
            24. Steuerfreie | a) zur gesetzl. Krankenversicherung 0| 00
            25. Arbeitnehmerbeiträge zur gesetzl. Krankenversich. 2.134 | 77
            26. Arbeitnehmerbeiträge zur sozialen Pflegeversich, 464 | 76
            27. Arbeitnehmerbeiträge zur Arbeitslosenversicherung 323 | 51
            """;

    @Test
    void liest_betraege_mit_euro_cent_strich() {
        var e = LohnsteuerbescheinigungLeser.lies(MIT_STRICHEN);
        assertThat(e.jahr()).contains(2025);
        assertThat(e.wert(BRUTTO)).isEqualTo(24_885_14);
        assertThat(e.wert(LOHNSTEUER)).isEqualTo(2_531_73);
        assertThat(e.wert(SOLI)).isZero();
        assertThat(e.wert(LOHNERSATZ)).isEqualTo(1_200_50);
        assertThat(e.wert(RV_ARBEITGEBER)).isEqualTo(2_314_34);
        assertThat(e.wert(RV_ARBEITNEHMER)).isEqualTo(2_314_34);
        assertThat(e.wert(KV)).isEqualTo(2_134_77);
        assertThat(e.wert(PV)).isEqualTo(464_76);
        assertThat(e.wert(AV)).isEqualTo(323_51);
    }

    @Test
    void liest_betraege_mit_komma_und_umbruch_in_der_beschriftung() {
        var e = LohnsteuerbescheinigungLeser.lies("""
                3. Bruttoarbeitslohn einschlQ.
                ____ Sachbezüge ahne 9. und 10, 14.870,00
                4. Einbehaltene Lohnsteuer von 3. 328,83
                Sendedatum: 20.02.2024
                """);
        assertThat(e.wert(BRUTTO)).isEqualTo(14_870_00);
        assertThat(e.wert(LOHNSTEUER)).isEqualTo(328_83);
        assertThat(e.jahr()).contains(2023);
    }

    @Test
    void fehlende_zeilen_bleiben_leer() {
        var e = LohnsteuerbescheinigungLeser.lies("15. Leistungen, die dem Progressionsvorbehalt\n16. Steuerfreier Arbeitslohn");
        assertThat(e.werte()).isEmpty();
        assertThat(e.jahr()).isEmpty();
    }
}
