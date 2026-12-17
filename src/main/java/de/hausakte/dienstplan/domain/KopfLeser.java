package de.hausakte.dienstplan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest Kopf- und Fußzeile einer „Dienstplanauskunft“ aus dem OCR-Text. */
public final class KopfLeser {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Pattern TITEL = Pattern.compile("(?i)Dienstplan\\s*auskun\\S*\\s+f\\S{0,2}r\\s+(.+?)\\s*\\[(\\d+)]");
    private static final Pattern ZEITRAUM = Pattern.compile("(\\d{2}\\.\\d{2}\\.\\d{4})\\s*[-–]\\s*(\\d{2}\\.\\d{2}\\.\\d{4})");
    private static final Pattern GESAMTZEIT = Pattern.compile("Gesamtzeit\\s*:\\s*(\\d{1,3}[.,]\\d{2})");
    private static final Pattern INDUSTRIE = Pattern.compile("Industrie\\s*:\\s*(\\d{1,3}[.,]\\d{2})");
    private static final Pattern ARBEITSTAGE = Pattern.compile("Arbeitstage\\s*:\\s*(\\d{1,2})");
    private static final Pattern DRUCK = Pattern.compile("(\\d{2}\\.\\d{2}\\.\\d{4})\\s+\\d{2}:\\d{2}:\\d{2}");
    private static final Pattern ERKENNUNG = Pattern.compile("(?i)Dienst\\s*plan\\s*auskun");

    private KopfLeser() {
    }

    public static boolean istDienstplan(String text) {
        return text != null && ERKENNUNG.matcher(text).find();
    }

    public static PlanKopf lies(String text) {
        String name = null, nr = null;
        Matcher t = TITEL.matcher(text);
        if (t.find()) {
            name = t.group(1).strip();
            nr = t.group(2);
        }
        LocalDate von = null, bis = null;
        Matcher z = ZEITRAUM.matcher(text);
        if (z.find()) {
            von = datum(z.group(1));
            bis = datum(z.group(2));
        }
        Integer gesamt = gruppe(GESAMTZEIT, text).flatMap(Zeitangaben::gesamtzeitMinuten).orElse(null);
        BigDecimal industrie = gruppe(INDUSTRIE, text).map(s -> new BigDecimal(s.replace(',', '.'))).orElse(null);
        Integer tage = gruppe(ARBEITSTAGE, text).map(Integer::valueOf).orElse(null);
        LocalDate erstellt = gruppe(DRUCK, text).map(KopfLeser::datum).orElse(null);
        return new PlanKopf(name, nr, von, bis, text.contains("Vorläufig"), gesamt, industrie, tage, erstellt);
    }

    private static java.util.Optional<String> gruppe(Pattern muster, String text) {
        Matcher m = muster.matcher(text);
        return m.find() ? java.util.Optional.of(m.group(1)) : java.util.Optional.empty();
    }

    private static LocalDate datum(String text) {
        try {
            return LocalDate.parse(text, DATUM);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
