package de.hausakte.dienstplan.domain;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.MonthDay;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest Zeitangaben so, wie sie auf Dienstplänen (und in der OCR) vorkommen. */
public final class Zeitangaben {

    /** Lockeres Muster für „HH:MM - HH:MM“ in allen gesehenen Schreibweisen; Gültigkeit wird danach geprüft. */
    public static final Pattern SPANNE = Pattern.compile(
            "(\\d{1,2})\\s*[:.]?\\s*(\\d{2})\\s*[-–—~]\\s*(\\d{1,2})\\s*[:.]?\\s*(\\d{2})");
    public static final Pattern DAUER = Pattern.compile("^(\\d{1,2})\\s*[:.,]?\\s*(\\d{2})$");
    private static final Pattern TAG_MONAT = Pattern.compile("^\\D{0,2}(\\d{1,2})[.,:]?(\\d{2})[.,]?$");
    private static final Pattern GESAMT = Pattern.compile("^(\\d{1,3})[.,:](\\d{2})$");

    public record Spanne(LocalTime von, LocalTime bis) {
        public boolean istGanztags() {
            return von.equals(LocalTime.MIDNIGHT) && bis.equals(LocalTime.MIDNIGHT);
        }
    }

    private Zeitangaben() {
    }

    public static Optional<Spanne> spanne(String text) {
        Matcher m = SPANNE.matcher(text);
        return m.find() ? spanne(m) : Optional.empty();
    }

    static Optional<Spanne> spanne(Matcher m) {
        Optional<LocalTime> von = uhrzeit(m.group(1), m.group(2));
        Optional<LocalTime> bis = uhrzeit(m.group(3), m.group(4));
        return von.isPresent() && bis.isPresent() ? Optional.of(new Spanne(von.get(), bis.get())) : Optional.empty();
    }

    public static Optional<LocalTime> uhrzeit(String text) {
        Matcher m = DAUER.matcher(text.strip());
        return m.matches() ? uhrzeit(m.group(1), m.group(2)) : Optional.empty();
    }

    private static Optional<LocalTime> uhrzeit(String stunde, String minute) {
        int h = Integer.parseInt(stunde), min = Integer.parseInt(minute);
        return h <= 23 && min <= 59 ? Optional.of(LocalTime.of(h, min)) : Optional.empty();
    }

    /** Stunden wie „10:30“, „1030“ oder „10.30“ in Minuten; nur plausible Dienstlängen (bis 20 Stunden). */
    public static Optional<Integer> dauerMinuten(String text) {
        Matcher m = DAUER.matcher(text.strip());
        if (!m.matches()) return Optional.empty();
        int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
        int gesamt = h * 60 + min;
        return min <= 59 && gesamt > 0 && gesamt <= 20 * 60 ? Optional.of(gesamt) : Optional.empty();
    }

    public static boolean siehtAusWieDatum(String text) {
        return TAG_MONAT.matcher(text.strip()).matches();
    }

    public static Optional<MonthDay> tagMonat(String text) {
        Matcher m = TAG_MONAT.matcher(text.strip());
        if (!m.matches()) return Optional.empty();
        try {
            return Optional.of(MonthDay.of(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    /** „126.45“ = 126 Stunden 45 Minuten (so druckt der Dienstplan die Gesamtzeit). */
    public static Optional<Integer> gesamtzeitMinuten(String text) {
        Matcher m = GESAMT.matcher(text.strip());
        if (!m.matches() || Integer.parseInt(m.group(2)) > 59) return Optional.empty();
        return Optional.of(Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)));
    }

    public static String hhmm(int minuten) {
        return "%d:%02d".formatted(minuten / 60, minuten % 60);
    }
}
