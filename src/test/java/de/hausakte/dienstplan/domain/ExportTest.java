package de.hausakte.dienstplan.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ExportTest {

    static Dienstplan plan() {
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 31; t++) tage.add(MonthDay.of(12, t));
        var zeilen = List.of(
                new Rohzeile(3, MonthDay.of(12, 4), Wochentag.FR, ZeilenArt.DIENST, LocalTime.of(19, 0), LocalTime.of(6, 30), 630,
                        "NORD Leitstelle", "Nachtschicht 1", "NSL", null, Set.of(), null),
                new Rohzeile(6, MonthDay.of(12, 7), Wochentag.MO, ZeilenArt.GANZTAGS, null, null, null, null,
                        "Freiwunsch - gesamt", null, "früh geht", Set.of(), null),
                new Rohzeile(7, MonthDay.of(12, 8), Wochentag.DI, ZeilenArt.DIENST, LocalTime.of(14, 30), LocalTime.of(0, 0), 540,
                        "NORD Leitstelle", "Tagschicht 2 Spät", "NSL2", null, Set.of(), null),
                new Rohzeile(20, MonthDay.of(12, 21), Wochentag.MO, ZeilenArt.GANZTAGS, null, null, null, null, "Urlaub", null,
                        null, Set.of(), null));
        var kopf = new PlanKopf("Mustermann, Daniel", "999", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), true, null, null, null, null);
        return Dienstplan.auswerten(kopf, new Rohtabelle(zeilen, tage), 2026, new Dienstnamen(List.of()));
    }

    @Test
    void csv_wie_vereinbart_mit_deutschen_zahlen() {
        assertThat(DienstplanCsv.text(plan(), "Daniel Mustermann")).isEqualTo("""
                datum;wochentag;name;schicht;beginn;ende;pause_min;stunden;bemerkung\r
                04.12.2026;Fr;Daniel Mustermann;Nachtschicht 1;19:00;06:30;60;10,50;NORD Leitstelle · NSL\r
                07.12.2026;Mo;Daniel Mustermann;Freiwunsch - gesamt;;;;0,00;früh geht\r
                08.12.2026;Di;Daniel Mustermann;Tagschicht 2 Spät;14:30;00:00;30;9,00;NORD Leitstelle · NSL2\r
                21.12.2026;Mo;Daniel Mustermann;Urlaub;;;;0,00;\r
                """);
    }

    @Test
    void csv_datei_beginnt_mit_bom_fuer_excel() {
        byte[] datei = DienstplanCsv.datei(plan(), "Daniel Mustermann");
        assertThat(datei).startsWith(0xEF, 0xBB, 0xBF);
        assertThat(new String(datei, 3, datei.length - 3, StandardCharsets.UTF_8)).startsWith("datum;");
    }

    @Test
    void csv_maskiert_semikolons_und_anfuehrungszeichen() {
        assertThat(DienstplanCsv.feld("a;b")).isEqualTo("\"a;b\"");
        assertThat(DienstplanCsv.feld("er sagte \"ja\"")).isEqualTo("\"er sagte \"\"ja\"\"\"");
    }

    final String ics = DienstplanIcs.text(plan(), "daniel", "Dienstplan Daniel", Instant.parse("2026-12-15T08:00:00Z"));

    @Test
    void ics_enthaelt_dienste_mit_zeitzone_und_stabiler_kennung() {
        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n");
        assertThat(ics).contains("BEGIN:VTIMEZONE\r\nTZID:Europe/Berlin");
        assertThat(ics).contains("UID:20261204-daniel@hausakte\r\n");
        assertThat(ics).contains("DTSTART;TZID=Europe/Berlin:20261204T190000\r\n");
        assertThat(ics).contains("DTEND;TZID=Europe/Berlin:20261205T063000\r\n");
        assertThat(ics).contains("SUMMARY:Nacht 19:00–06:30 (NORD Leitstelle)\r\n");
        assertThat(ics).contains("SUMMARY:Spät 14:30–00:00 (NORD Leitstelle)\r\n");
        assertThat(ics).contains("DTEND;TZID=Europe/Berlin:20261209T000000\r\n");
    }

    @Test
    void ics_urlaub_ganztaegig_freiwunsch_nicht() {
        assertThat(ics).contains("UID:20261221-daniel@hausakte\r\nDTSTAMP:20261215T080000Z\r\nDTSTART;VALUE=DATE:20261221\r\n"
                + "DTEND;VALUE=DATE:20261222\r\nSUMMARY:Urlaub\r\n");
        assertThat(ics).doesNotContain("Freiwunsch");
        assertThat(ics.split("BEGIN:VEVENT", -1)).hasSize(4); // 2 Dienste + 1 Urlaub
    }

    @Test
    void ics_beschreibung_mit_stunden_und_pause() {
        assertThat(ics).contains("DESCRIPTION:Nachtschicht 1\\n10\\,50 Std.\\, Pause 60 Min.\r\n");
    }

    @Test
    void ics_sequence_steigt_mit_jedem_export_damit_kalender_aenderungen_uebernehmen() {
        String spaeter = DienstplanIcs.text(plan(), "daniel", "Dienstplan Daniel", Instant.parse("2026-12-20T08:00:00Z"));
        assertThat(sequence(spaeter)).isGreaterThan(sequence(ics));
    }

    static long sequence(String ics) {
        return Long.parseLong(ics.replaceAll("(?s).*?SEQUENCE:(\\d+).*", "$1"));
    }
}
