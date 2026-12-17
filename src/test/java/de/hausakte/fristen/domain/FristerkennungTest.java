package de.hausakte.fristen.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FristerkennungTest {

    final LocalDate erfasst = LocalDate.of(2026, 12, 15);

    @Test
    void zahlungsziel() {
        var f = Fristerkennung.finde("Rechnung Nr. 4711. Bitte zahlbar bis 08.01.2027 auf das Konto …", erfasst);
        assertThat(f).singleElement().satisfies(x -> {
            assertThat(x.datum()).isEqualTo(LocalDate.of(2027, 1, 8));
            assertThat(x.art()).isEqualTo(Fristart.ZAHLUNG);
            assertThat(x.beschreibung()).contains("zahlbar bis 08.01.2027");
            assertThat(x.unsicher()).isFalse();
        });
    }

    @Test
    void frist_mit_ausgeschriebenem_monat() {
        var f = Fristerkennung.finde("Reichen Sie die Unterlagen spätestens am 31. Januar 2027 ein.", erfasst);
        assertThat(f).singleElement().satisfies(x -> {
            assertThat(x.datum()).isEqualTo(LocalDate.of(2027, 1, 31));
            assertThat(x.art()).isEqualTo(Fristart.FRIST);
        });
    }

    @Test
    void kuendigungstermin() {
        var f = Fristerkennung.finde("Der Vertrag ist mit einer Frist von 3 Monaten zum 31.03.2027 kündbar.", erfasst);
        assertThat(f).extracting(Frist::art).contains(Fristart.KUENDIGUNG);
        assertThat(f).extracting(Frist::datum).contains(LocalDate.of(2027, 3, 31));
    }

    @Test
    void termin_mit_uhrzeit() {
        var f = Fristerkennung.finde("Ihr Termin: am 12.01.2027 um 09:30 Uhr in Zimmer 112.", erfasst);
        assertThat(f).singleElement().satisfies(x -> {
            assertThat(x.art()).isEqualTo(Fristart.TERMIN);
            assertThat(x.uhrzeit()).hasToString("09:30");
        });
    }

    @Test
    void relative_frist_wird_umgerechnet_und_ist_unsicher() {
        var f = Fristerkennung.finde("Gegen diesen Bescheid kann innerhalb eines Monats nach Bekanntgabe Widerspruch eingelegt werden.",
                erfasst);
        assertThat(f).singleElement().satisfies(x -> {
            assertThat(x.datum()).isEqualTo(LocalDate.of(2027, 1, 15));
            assertThat(x.unsicher()).isTrue();
        });
        assertThat(Fristerkennung.finde("Bitte innerhalb von 14 Tagen bezahlen.", erfasst))
                .extracting(Frist::datum).containsExactly(LocalDate.of(2026, 12, 29));
    }

    @Test
    void vergangene_daten_und_geburtsdaten_sind_keine_fristen() {
        assertThat(Fristerkennung.finde("Geburtsdatum 01.01.1990, Eintritt 02.01.2024, bis zum 01.03.2020 gezahlt", erfasst)).isEmpty();
        assertThat(Fristerkennung.finde("Datum 26.03.2026 Kundennummer 123D456789", erfasst)).isEmpty();
    }

    @Test
    void dieselbe_frist_wird_nur_einmal_gemeldet() {
        assertThat(Fristerkennung.finde("zahlbar bis 08.01.2027. Nochmals: zahlbar bis 08.01.2027!", erfasst)).hasSize(1);
    }

    @Test
    void stufen_nach_naehe() {
        var heute = LocalDate.of(2026, 12, 15);
        assertThat(Frist.dringlichkeit(LocalDate.of(2026, 12, 10), heute)).isEqualTo(Frist.Dringlichkeit.UEBERFAELLIG);
        assertThat(Frist.dringlichkeit(LocalDate.of(2026, 12, 20), heute)).isEqualTo(Frist.Dringlichkeit.BALD);
        assertThat(Frist.dringlichkeit(LocalDate.of(2027, 2, 1), heute)).isEqualTo(Frist.Dringlichkeit.SPAETER);
    }
}
