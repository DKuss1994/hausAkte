package de.hausakte.fristen.domain;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/** Offene Fristen als Kalender: ganztägig (Termine mit Uhrzeit), Erinnerung 3 Tage vorher, stabile UIDs. */
public final class FristenIcs {

    public record Eintrag(UUID id, Frist frist, String titel) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter ZEIT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private FristenIcs() {
    }

    public static String text(List<Eintrag> eintraege, Instant jetzt) {
        var sb = new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//hausAkte//Fristen//DE\r\nCALSCALE:GREGORIAN\r\n"
                + "METHOD:PUBLISH\r\nX-WR-CALNAME:Fristen hausAkte\r\nX-WR-TIMEZONE:Europe/Berlin\r\n");
        for (Eintrag e : eintraege) {
            Frist f = e.frist();
            sb.append("BEGIN:VEVENT\r\nUID:frist-").append(e.id()).append("@hausakte\r\nDTSTAMP:").append(UTC.format(jetzt)).append("\r\n");
            if (f.uhrzeit() != null) {
                sb.append("DTSTART;TZID=Europe/Berlin:").append(ZEIT.format(f.datum().atTime(f.uhrzeit()))).append("\r\n")
                        .append("DTEND;TZID=Europe/Berlin:").append(ZEIT.format(f.datum().atTime(f.uhrzeit()).plusHours(1))).append("\r\n");
            } else {
                sb.append("DTSTART;VALUE=DATE:").append(TAG.format(f.datum())).append("\r\n")
                        .append("DTEND;VALUE=DATE:").append(TAG.format(f.datum().plusDays(1))).append("\r\n");
            }
            sb.append("SUMMARY:").append(text(f.art().anzeige() + ": " + e.titel())).append("\r\n")
                    .append("DESCRIPTION:").append(text(f.beschreibung())).append("\r\n")
                    .append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:").append(text(f.art().anzeige() + ": " + e.titel()))
                    .append("\r\nTRIGGER:-P3D\r\nEND:VALARM\r\nEND:VEVENT\r\n");
        }
        return sb.append("END:VCALENDAR\r\n").toString();
    }

    static String text(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n");
    }
}
