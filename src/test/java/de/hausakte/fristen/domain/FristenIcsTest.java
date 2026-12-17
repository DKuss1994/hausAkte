package de.hausakte.fristen.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FristenIcsTest {

    @Test
    void ganztaegig_und_mit_uhrzeit_mit_erinnerung_und_maskierung() {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        String ics = FristenIcs.text(List.of(
                new FristenIcs.Eintrag(id, new Frist(LocalDate.of(2027, 1, 8), null, Fristart.ZAHLUNG, "zahlbar bis 08.01.2027; sofort", false),
                        "Stromrechnung, Januar"),
                new FristenIcs.Eintrag(UUID.randomUUID(), new Frist(LocalDate.of(2027, 1, 12), LocalTime.of(9, 30), Fristart.TERMIN, "Termin", false),
                        "Jobcenter")), Instant.parse("2026-12-15T10:00:00Z"));

        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n")
                .contains("UID:frist-00000000-0000-0000-0000-000000000001@hausakte\r\n")
                .contains("DTSTART;VALUE=DATE:20270108\r\nDTEND;VALUE=DATE:20270109\r\n")
                .contains("SUMMARY:Zahlung: Stromrechnung\\, Januar\r\n")
                .contains("DESCRIPTION:zahlbar bis 08.01.2027\\; sofort\r\n")
                .contains("DTSTART;TZID=Europe/Berlin:20270112T093000\r\nDTEND;TZID=Europe/Berlin:20270112T103000\r\n")
                .contains("TRIGGER:-P3D");
    }
}
