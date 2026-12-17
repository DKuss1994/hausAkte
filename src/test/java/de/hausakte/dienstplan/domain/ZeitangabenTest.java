package de.hausakte.dienstplan.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalTime;
import java.time.MonthDay;

import static org.assertj.core.api.Assertions.assertThat;

class ZeitangabenTest {

    @ParameterizedTest(name = "„{0}“")
    @CsvSource(delimiter = '|', value = {
            "19:00 - 06:30|19:00|06:30",
            "19:00-06:30|19:00|06:30",
            "1900-0630|19:00|06:30",
            "05.00-14.30|05:00|14:30",
            "0500-1430|05:00|14:30",
            "14:30 – 00:00|14:30|00:00",
            "6:00 - 18:00|06:00|18:00"})
    void liest_uhrzeitspannen_in_allen_gesehenen_schreibweisen(String text, LocalTime von, LocalTime bis) {
        var spanne = Zeitangaben.spanne(text).orElseThrow();
        assertThat(spanne.von()).isEqualTo(von);
        assertThat(spanne.bis()).isEqualTo(bis);
    }

    @Test
    void unmoegliche_uhrzeiten_sind_keine_spanne() {
        assertThat(Zeitangaben.spanne("48:00-06:00")).isEmpty();
        assertThat(Zeitangaben.spanne("19:75-06:00")).isEmpty();
        assertThat(Zeitangaben.spanne("Urlaub")).isEmpty();
    }

    @ParameterizedTest(name = "„{0}“ = {1} min")
    @CsvSource({"10:30,630", "1030,630", "10.30,630", "0930,570", "09:00,540", "11:15,675", "9:30,570"})
    void liest_stunden_als_minuten(String text, int minuten) {
        assertThat(Zeitangaben.dauerMinuten(text)).contains(minuten);
    }

    @Test
    void unplausible_stunden_sind_ungueltig() {
        assertThat(Zeitangaben.dauerMinuten("0000")).isEmpty();
        assertThat(Zeitangaben.dauerMinuten("25:00")).isEmpty();
        assertThat(Zeitangaben.dauerMinuten("10:75")).isEmpty();
    }

    @ParameterizedTest(name = "„{0}“")
    @CsvSource({"04.12,4,12", "04.12.,4,12", "0412,4,12", "‚0612,6,12", "31.12,31,12"})
    void liest_tag_und_monat(String text, int tag, int monat) {
        assertThat(Zeitangaben.tagMonat(text)).contains(MonthDay.of(monat, tag));
    }

    @Test
    void unmoegliches_datum_ist_leer() {
        assertThat(Zeitangaben.tagMonat("4512.")).isEmpty();
        assertThat(Zeitangaben.tagMonat("NORD")).isEmpty();
    }

    @Test
    void gesamtzeit_im_format_stunden_punkt_minuten() {
        assertThat(Zeitangaben.gesamtzeitMinuten("126.45")).contains(126 * 60 + 45);
        assertThat(Zeitangaben.gesamtzeitMinuten("100,30")).contains(100 * 60 + 30);
    }

    @Test
    void wochentage_auch_mit_ocr_rauschen() {
        assertThat(Wochentag.aus("Fr")).contains(Wochentag.FR);
        assertThat(Wochentag.aus("Sa.")).contains(Wochentag.SA);
        assertThat(Wochentag.aus("Mi")).contains(Wochentag.MI);
        assertThat(Wochentag.aus("NORD")).isEmpty();
        assertThat(Wochentag.FR.kurz()).isEqualTo("Fr");
    }
}
