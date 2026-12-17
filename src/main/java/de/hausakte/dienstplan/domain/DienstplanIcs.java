package de.hausakte.dienstplan.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Kalenderdatei (RFC 5545) im mit FamilyWall getesteten Format (ADR-0011): Dienste mit Uhrzeit, Urlaub ganztägig,
 * Freiwünsche nicht. Stabile UIDs je Tag und steigende SEQUENCE, damit ein erneuter Import Termine aktualisiert.
 */
public final class DienstplanIcs {

    private static final DateTimeFormatter LOKAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm");
    private static final long SEQUENCE_BASIS = Instant.parse("2026-01-01T00:00:00Z").getEpochSecond();

    private DienstplanIcs() {
    }

    public static String text(Dienstplan plan, String uidKuerzel, String kalendername, Instant jetzt) {
        var ics = new StringBuilder();
        String stempel = UTC.format(jetzt);
        long sequence = Math.max(0, (jetzt.getEpochSecond() - SEQUENCE_BASIS) / 60);
        zeile(ics, "BEGIN:VCALENDAR");
        zeile(ics, "VERSION:2.0");
        zeile(ics, "PRODID:-//hausAkte//Dienstplan//DE");
        zeile(ics, "CALSCALE:GREGORIAN");
        zeile(ics, "METHOD:PUBLISH");
        zeile(ics, "X-WR-CALNAME:" + text(kalendername));
        zeile(ics, "X-WR-TIMEZONE:Europe/Berlin");
        for (String z : new String[]{"BEGIN:VTIMEZONE", "TZID:Europe/Berlin",
                "BEGIN:DAYLIGHT", "TZOFFSETFROM:+0100", "TZOFFSETTO:+0200", "TZNAME:CEST", "DTSTART:19700329T020000",
                "RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=-1SU", "END:DAYLIGHT",
                "BEGIN:STANDARD", "TZOFFSETFROM:+0200", "TZOFFSETTO:+0100", "TZNAME:CET", "DTSTART:19701025T030000",
                "RRULE:FREQ=YEARLY;BYMONTH=10;BYDAY=-1SU", "END:STANDARD", "END:VTIMEZONE"}) {
            zeile(ics, z);
        }
        for (DienstplanZeile z : plan.zeilen()) {
            if (z.datum() == null) continue;
            String uid = "UID:" + TAG.format(z.datum()) + "-" + uidKuerzel + "@hausakte";
            if (z.istDienst() && z.beginnZeitpunkt() != null && z.endeZeitpunkt() != null) {
                String ort = z.auftrag() == null ? "" : " (" + z.auftrag() + ")";
                String titel = kurz(z.dienst()) + " " + UHR.format(z.beginn()) + "–" + UHR.format(z.ende()) + ort;
                String stunden = z.stundenMin() == null ? "?" : String.format(Locale.GERMANY, "%.2f", z.stundenMin() / 60.0);
                String beschreibung = (z.dienst() == null ? "Dienst" : z.dienst()) + "\n" + stunden + " Std., Pause "
                        + (z.pauseMin() == null ? "?" : z.pauseMin()) + " Min." + (z.bemerkung() == null ? "" : "\n" + z.bemerkung());
                zeile(ics, "BEGIN:VEVENT");
                zeile(ics, uid);
                zeile(ics, "DTSTAMP:" + stempel);
                zeile(ics, "DTSTART;TZID=Europe/Berlin:" + LOKAL.format(z.beginnZeitpunkt()));
                zeile(ics, "DTEND;TZID=Europe/Berlin:" + LOKAL.format(z.endeZeitpunkt()));
                zeile(ics, "SUMMARY:" + text(titel));
                zeile(ics, "DESCRIPTION:" + text(beschreibung));
                if (z.auftrag() != null) zeile(ics, "LOCATION:" + text(z.auftrag()));
                zeile(ics, "SEQUENCE:" + sequence);
                zeile(ics, "TRANSP:OPAQUE");
                zeile(ics, "END:VEVENT");
            } else if (!z.istDienst() && z.dienst() != null && z.dienst().toLowerCase(Locale.GERMAN).startsWith("urlaub")) {
                zeile(ics, "BEGIN:VEVENT");
                zeile(ics, uid);
                zeile(ics, "DTSTAMP:" + stempel);
                zeile(ics, "DTSTART;VALUE=DATE:" + TAG.format(z.datum()));
                zeile(ics, "DTEND;VALUE=DATE:" + TAG.format(z.datum().plusDays(1)));
                zeile(ics, "SUMMARY:Urlaub");
                zeile(ics, "SEQUENCE:" + sequence);
                zeile(ics, "TRANSP:TRANSPARENT");
                zeile(ics, "END:VEVENT");
            }
        }
        zeile(ics, "END:VCALENDAR");
        return ics.toString();
    }

    static String kurz(String dienst) {
        if (dienst == null) return "Dienst";
        if (dienst.contains("Nacht")) return "Nacht";
        if (dienst.contains("Spät")) return "Spät";
        if (dienst.contains("Früh")) return "Früh";
        if (dienst.startsWith("Tagschicht 1")) return "Tag";
        return dienst;
    }

    /** Text-Werte maskieren (RFC 5545, 3.3.11). */
    static String text(String wert) {
        return wert.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n");
    }

    /** Zeilen über 75 Byte falten (RFC 5545, 3.1), ohne UTF-8-Zeichen zu zerteilen. */
    private static void zeile(StringBuilder ics, String inhalt) {
        int bytes = 0;
        int max = 75;
        for (int i = 0; i < inhalt.length(); ) {
            int cp = inhalt.codePointAt(i);
            int laenge = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + laenge > max) {
                ics.append("\r\n ");
                bytes = 1;
                max = 75;
            }
            ics.appendCodePoint(cp);
            bytes += laenge;
            i += Character.charCount(cp);
        }
        ics.append("\r\n");
    }
}
