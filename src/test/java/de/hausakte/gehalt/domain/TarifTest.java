package de.hausakte.gehalt.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TarifTest {

    static Schichtdaten dienst(int tag, int monat, String dienst, String von, String bis, int stundenMin) {
        return new Schichtdaten(LocalDate.of(2026, monat, tag), dienst, LocalTime.parse(von), LocalTime.parse(bis), stundenMin);
    }

    final Tarif tarif = Tarif.NRW_SICHERHEIT;

    @Test
    void satz_haengt_von_dienst_und_datum_ab() {
        assertThat(tarif.satz("Tagschicht 1", LocalDate.of(2026, 2, 14))).isEqualTo(Geldbetrag.aus("19,54"));
        assertThat(tarif.satz("Nachtschicht 1", LocalDate.of(2026, 5, 3))).as("laut Abrechnungen ab 05.2026").isEqualTo(Geldbetrag.aus("19,51"));
        assertThat(tarif.satz("Nachtschicht 1", LocalDate.of(2026, 1, 31))).isEqualTo(Geldbetrag.aus("18,85"));
        assertThat(tarif.satz("Tagschicht 2 Spät", LocalDate.of(2026, 2, 1))).isEqualTo(Geldbetrag.aus("17,91"));
        assertThat(tarif.satz("Tagschicht 2 Früh", LocalDate.of(2025, 12, 1))).isEqualTo(Geldbetrag.aus("17,30"));
    }

    @Test
    void spaetdienst_hat_zwei_nachtstunden_die_pause_liegt_nicht_in_der_nacht() {
        var soll = tarif.soll(List.of(dienst(11, 2, "Tagschicht 2 Spät", "14:30", "00:00", 540)));
        assertThat(soll.nachtMinuten()).isEqualTo(120);
        assertThat(soll.minutenNormal()).isEqualTo(540);
    }

    @Test
    void sonntag_und_nacht_kommen_zusammen() {
        // 01.02.2026 (Sonntag) 05:00–14:30, 9,5 Std.: 1 Std. Nacht, 9,5 Std. Sonntag
        var soll = tarif.soll(List.of(dienst(1, 2, "Tagschicht 2 Früh", "05:00", "14:30", 570)));
        assertThat(soll.nachtMinuten()).isEqualTo(60);
        assertThat(soll.sonntagMinuten()).isEqualTo(570);
    }

    @Test
    void feiertag_auf_sonntag_zaehlt_100_prozent_nicht_150() {
        // Ostersonntag 05.04.2026 06:00–18:00 T1
        var soll = tarif.soll(List.of(dienst(5, 4, "Tagschicht 1", "06:00", "18:00", 720)));
        assertThat(soll.feiertagMinuten()).isEqualTo(720);
        assertThat(soll.sonntagMinuten()).isZero();
        assertThat(soll.minutenT1()).isEqualTo(720);
    }

    @Test
    void silvester_ist_erst_ab_14_uhr_feiertag() {
        var soll = tarif.soll(List.of(dienst(31, 12, "Tagschicht 2 Früh", "05:00", "14:30", 570)));
        assertThat(soll.feiertagMinuten()).isEqualTo(30);
        assertThat(soll.nachtMinuten()).isEqualTo(60);
    }

    @Test
    void februar_2026_wie_im_plan() {
        var plan = List.of(dienst(1, 2, "Tagschicht 2 Früh", "05:00", "14:30", 570),
                dienst(11, 2, "Tagschicht 2 Spät", "14:30", "00:00", 540),
                dienst(14, 2, "Tagschicht 1", "06:00", "18:00", 720), dienst(15, 2, "Tagschicht 1", "06:00", "18:00", 720),
                dienst(19, 2, "Tagschicht 2 Spät", "14:30", "00:00", 540), dienst(20, 2, "Tagschicht 2 Spät", "14:30", "00:00", 540),
                dienst(21, 2, "Tagschicht 2 Spät", "14:30", "00:00", 570), dienst(22, 2, "Tagschicht 2 Spät", "14:30", "00:00", 570),
                dienst(23, 2, "Tagschicht 2 Spät", "14:30", "00:00", 540), dienst(28, 2, "Tagschicht 1", "06:00", "18:00", 720));
        var soll = tarif.soll(plan);
        assertThat(soll.minutenNormal()).isEqualTo(3870); // 64,5 Std.
        assertThat(soll.minutenT1()).isEqualTo(2160);     // 36 Std.
        assertThat(soll.nachtMinuten()).isEqualTo(780);   // 13 Std.
        assertThat(soll.sonntagMinuten()).isEqualTo(1860); // 31 Std.
        assertThat(soll.feiertagMinuten()).isZero();
        assertThat(soll.mehrarbeitMinuten()).isZero();
    }
}
