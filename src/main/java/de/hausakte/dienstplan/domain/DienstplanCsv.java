package de.hausakte.dienstplan.domain;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** CSV: Trennzeichen „;“, deutsche Zahlen, UTF-8 mit BOM (Excel-tauglich), Zeilenende CRLF. */
public final class DienstplanCsv {

    public static final String KOPFZEILE = "datum;wochentag;name;schicht;beginn;ende;pause_min;stunden;bemerkung";
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm");

    private DienstplanCsv() {
    }

    public static byte[] datei(Dienstplan plan, String name) {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] text = text(plan, name).getBytes(StandardCharsets.UTF_8);
        byte[] alles = new byte[bom.length + text.length];
        System.arraycopy(bom, 0, alles, 0, bom.length);
        System.arraycopy(text, 0, alles, bom.length, text.length);
        return alles;
    }

    public static String text(Dienstplan plan, String name) {
        var sb = new StringBuilder(KOPFZEILE).append("\r\n");
        for (DienstplanZeile z : plan.zeilen()) {
            boolean dienst = z.istDienst();
            String bemerkung = dienst
                    ? Stream.of(z.auftrag(), z.taetigkeit(), z.bemerkung()).filter(Objects::nonNull).collect(Collectors.joining(" · "))
                    : z.bemerkung() == null ? "" : z.bemerkung();
            sb.append(String.join(";",
                    z.datum() == null ? "" : DATUM.format(z.datum()),
                    z.datum() == null ? "" : Wochentag.von(z.datum().getDayOfWeek()).kurz(),
                    feld(name),
                    feld(z.dienst()),
                    dienst && z.beginn() != null ? UHR.format(z.beginn()) : "",
                    dienst && z.ende() != null ? UHR.format(z.ende()) : "",
                    dienst && z.pauseMin() != null ? String.valueOf(z.pauseMin()) : "",
                    String.format(Locale.GERMANY, "%.2f", dienst && z.stundenMin() != null ? z.stundenMin() / 60.0 : 0.0),
                    feld(bemerkung))).append("\r\n");
        }
        return sb.toString();
    }

    static String feld(String wert) {
        if (wert == null) return "";
        if (wert.contains(";") || wert.contains("\"") || wert.contains("\n")) {
            return "\"" + wert.replace("\"", "\"\"") + "\"";
        }
        return wert;
    }
}
