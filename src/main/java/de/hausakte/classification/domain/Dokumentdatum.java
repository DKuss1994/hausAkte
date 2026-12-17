package de.hausakte.classification.domain;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Findet das Datum eines Dokuments (Briefdatum, Abrechnungsmonat, Zeitraumbeginn). */
public final class Dokumentdatum {

    private static final String D = "(\\d{1,2})[. ](\\d{1,2})[. ](\\d{4})";
    private static final Pattern BESCHRIFTET = Pattern.compile("(?i)(?:datum|vom|den)\\s*:?\\s*" + D);
    private static final Pattern ORT = Pattern.compile("\\p{Lu}[\\p{L}-]+,\\s*(?:den\\s+)?" + D);
    private static final Pattern ABRECHNUNG = Pattern.compile("(?i)abrechnung\\s+(\\d{2})[./](\\d{4})(?!\\d)");
    private static final Pattern ZEITRAUM = Pattern.compile("(\\d{2})\\.(\\d{2})\\.(\\d{4})\\s*[-–]\\s*\\d{2}\\.\\d{2}\\.\\d{4}");
    private static final Pattern ALLE = Pattern.compile("(?<!\\d)(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})(?!\\d)");
    private static final Pattern GEBURT = Pattern.compile("(?i)(geburt|geb\\.|eintritt)[^\\n]{0,40}$");

    private Dokumentdatum() {
    }

    public static Optional<LocalDate> finde(String text, LocalDate erfasst) {
        if (text == null) return Optional.empty();
        for (Pattern p : new Pattern[]{BESCHRIFTET, ORT, ZEITRAUM}) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                var d = datum(m.group(1), m.group(2), m.group(3), erfasst);
                if (d.isPresent()) return d;
            }
        }
        Matcher a = ABRECHNUNG.matcher(text);
        if (a.find()) {
            try {
                var ym = YearMonth.of(Integer.parseInt(a.group(2)), Integer.parseInt(a.group(1)));
                if (plausibel(ym.atEndOfMonth(), erfasst)) return Optional.of(ym.atEndOfMonth());
            } catch (DateTimeException ignoriert) {
                // weiter mit den anderen Mustern
            }
        }
        Matcher m = ALLE.matcher(text);
        while (m.find()) {
            String davor = text.substring(Math.max(0, m.start() - 40), m.start());
            if (GEBURT.matcher(davor).find()) continue;
            var d = datum(m.group(1), m.group(2), m.group(3), erfasst);
            if (d.isPresent()) return d;
        }
        return Optional.empty();
    }

    private static Optional<LocalDate> datum(String tag, String monat, String jahr, LocalDate erfasst) {
        try {
            LocalDate d = LocalDate.of(Integer.parseInt(jahr), Integer.parseInt(monat), Integer.parseInt(tag));
            return plausibel(d, erfasst) ? Optional.of(d) : Optional.empty();
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    /** Dokumente sind höchstens 15 Jahre alt und liegen höchstens ein Jahr in der Zukunft. */
    private static boolean plausibel(LocalDate d, LocalDate erfasst) {
        return !d.isBefore(erfasst.minusYears(15)) && !d.isAfter(erfasst.plusYears(1));
    }
}
