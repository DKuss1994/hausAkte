package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AbrechnungTest {

    static final String FEBRUAR = """
            Lohn- und Gehaltsabrechnung 02.2026
            Muster Sicherheit GmbH & Co KG 01.01.1990 02.01.2024 777
            2000 Zeitlohn 46,00 17,91 823,86 * * *
            2010 Urlaubsentgelt 33,16 17,91 593,90 * * *
            2013 Entgeltfortzahlung Lohnsatz 38,40 17,91 687,74 * * *
            2301 Zuschlag 10% st/svfrei 10,00 17,91 10,000 17,91 *
            2307 Zuschlag 50% st/svfrei 9,50 17,91 50,000 85,07 *
            2603 Zeitlohn 9,00 19,54 175,86 * * *
            GESAMTBRUTTO: 2.384,34 4.956,59
            Lohnsteuer 147,16 315,07
            KV-Beitrag AN 197,22 403,29
            RV-Beitrag AN 212,17 433,85
            AV-Beitrag AN 29,66 60,65
            PV-Beitrag AN 41,06 83,97
            Summe gesetzlicher Abzüge -627,27
            NETTOVERDIENST: 1.757,07 3.659,76
            ZAHLBETRAG: 1.757,07
            """;

    static Abrechnung lies(String text) {
        return AbrechnungsLeser.lies(text).geprueft(Tarif.NRW_SICHERHEIT);
    }

    @Test
    void liest_monat_arbeitgeber_positionen_und_summen() {
        var a = lies(FEBRUAR);
        assertThat(a.monat()).isEqualTo(YearMonth.of(2026, 2));
        assertThat(a.arbeitgeber()).isEqualTo("Muster Sicherheit GmbH & Co KG");
        assertThat(a.positionen()).hasSize(6);
        assertThat(a.positionen().get(4)).satisfies(p -> {
            assertThat(p.lohnart()).isEqualTo("2307");
            assertThat(p.text()).isEqualTo("Zuschlag 50% st/svfrei");
            assertThat(p.zuschlagProzent()).isEqualTo(50);
            assertThat(p.betrag()).isEqualTo(Geldbetrag.aus("85,07"));
        });
        assertThat(a.brutto()).isEqualTo(Geldbetrag.aus("2.384,34"));
        assertThat(a.abzuege()).containsEntry("RV-Beitrag", Geldbetrag.aus("212,17"));
        assertThat(a.summeAbzuege()).isEqualTo(Geldbetrag.aus("627,27"));
        assertThat(a.netto()).isEqualTo(Geldbetrag.aus("1.757,07"));
        assertThat(a.auszahlung()).isEqualTo(Geldbetrag.aus("1.757,07"));
    }

    @Test
    void richtige_abrechnung_besteht_alle_pruefungen() {
        var a = lies(FEBRUAR);
        assertThat(a.befunde()).isEmpty();
        assertThat(a.istSicher()).isTrue();
    }

    @Test
    void falsch_gelesene_ziffer_faellt_bei_der_summenpruefung_auf() {
        var a = lies(FEBRUAR.replace("GESAMTBRUTTO: 2.384,34", "GESAMTBRUTTO: 2.324,34"));
        assertThat(a.istSicher()).isFalse();
        assertThat(a.befunde()).anyMatch(b -> b.contains("Summe der Lohnarten") && b.contains("2.384,34"));
    }

    @Test
    void unlesbarer_betrag_und_falsche_zeilenrechnung_werden_markiert() {
        // Brutto passt nicht zur Berichtigung (selbst verlesen) → nichts wird automatisch geändert
        var a = lies(FEBRUAR.replace("593,90", "5x3,90").replace("823,86", "823,25").replace("GESAMTBRUTTO: 2.384,34", "GESAMTBRUTTO: 2.884,34"));
        assertThat(a.positionen().get(1).unsicher()).isTrue();
        assertThat(a.positionen().getFirst().unsicher()).as("46 × 17,91 = 823,86").isTrue();
        assertThat(a.istSicher()).isFalse();
    }

    @Test
    void verlesene_zeilen_werden_ueber_das_brutto_berichtigt() {
        var a = lies(FEBRUAR.replace("593,90", "59390").replace("823,86", "823,25"));
        assertThat(a.positionen().get(1).betrag()).isEqualTo(Geldbetrag.aus("593,90"));
        assertThat(a.positionen().getFirst().betrag()).isEqualTo(Geldbetrag.aus("823,86"));
        assertThat(a.hinweise()).hasSize(1);
        assertThat(a.istSicher()).isTrue();
    }

    @Test
    void fehlende_abzugszeile_wird_bemerkt() {
        var a = lies(FEBRUAR.replace("RV-Beitrag AN 212,17 433,85\n", ""));
        assertThat(a.befunde()).isEmpty();
        assertThat(a.hinweise()).anyMatch(h -> h.contains("Abzüge"));
        var unbestaetigt = lies(FEBRUAR.replace("RV-Beitrag AN 212,17 433,85\n", "").replace("NETTOVERDIENST: 1.757,07", "NETTOVERDIENST: 1.957,07"));
        assertThat(unbestaetigt.befunde()).anyMatch(b -> b.contains("Abzüge"));
    }

    @Test
    void monat_der_nicht_zum_stundensatz_passt_wird_markiert() {
        var a = lies(FEBRUAR.replace("Gehaltsabrechnung 02.2026", "Gehaltsabrechnung 02.2025"));
        assertThat(a.befunde()).anyMatch(b -> b.contains("Monat") && b.contains("17,91"));
    }

    @Test
    void ist_werte_fuer_den_abgleich() {
        var ist = lies(FEBRUAR).ist(Tarif.NRW_SICHERHEIT);
        assertThat(ist.minutenNormal()).isEqualTo(46 * 60);
        assertThat(ist.minutenT1()).isEqualTo(9 * 60);
        assertThat(ist.nachtMinuten()).isEqualTo(600);
        assertThat(ist.sonntagOderFeiertag50Minuten()).isEqualTo(570);
        assertThat(ist.urlaubMinuten()).isEqualTo(1990); // 33,16 Std.
        assertThat(ist.krankMinuten()).isEqualTo(2304);  // 38,40 Std.
    }

    @Test
    void abgleich_zeigt_die_abweichungen_zum_dienstplan() {
        var plan = List.of(new Schichtdaten(LocalDate.of(2026, 2, 15), "Tagschicht 1", LocalTime.of(6, 0), LocalTime.of(18, 0), 720),
                new Schichtdaten(LocalDate.of(2026, 2, 22), "Tagschicht 2 Spät", LocalTime.of(14, 30), LocalTime.of(0, 0), 570));
        var abgleich = Abgleich.vergleiche(Tarif.NRW_SICHERHEIT.soll(plan), lies(FEBRUAR).ist(Tarif.NRW_SICHERHEIT));

        assertThat(abgleich.zeilen()).extracting(Abgleich.Zeile::name)
                .containsExactly("Stunden Grundsatz", "Stunden T1-Satz", "Nachtstunden (10 %)", "Sonntagsstunden (50 %)", "Feiertagsstunden (100 %)");
        var sonntag = abgleich.zeilen().get(3);
        assertThat(sonntag.soll()).isEqualTo("21:30");
        assertThat(sonntag.ist()).isEqualTo("9:30");
        assertThat(sonntag.abweichung()).isTrue();
        assertThat(abgleich.hinweise()).anyMatch(h -> h.contains("Krank") && h.contains("38,40"));
    }
}
