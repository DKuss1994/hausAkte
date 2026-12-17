package de.hausakte.fristen.domain;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Findet Fristen im Text: ein Datum (in der Zukunft) mit einem passenden Signalwort davor oder dahinter. */
public final class Fristerkennung {

    private static final Map<String, Integer> MONATE = Map.ofEntries(Map.entry("januar", 1), Map.entry("februar", 2),
            Map.entry("märz", 3), Map.entry("maerz", 3), Map.entry("april", 4), Map.entry("mai", 5), Map.entry("juni", 6),
            Map.entry("juli", 7), Map.entry("august", 8), Map.entry("september", 9), Map.entry("oktober", 10),
            Map.entry("november", 11), Map.entry("dezember", 12));
    private static final Pattern DATUM = Pattern.compile(
            "(?<!\\d)(\\d{1,2})\\.\\s?(\\d{1,2})\\.\\s?(\\d{4}|\\d{2})(?!\\d)"
                    + "|(?<!\\d)(\\d{1,2})\\.\\s*(januar|februar|märz|maerz|april|mai|juni|juli|august|september|oktober|november|dezember)\\s+(\\d{4})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern UHRZEIT = Pattern.compile("^\\s*(?:,\\s*)?um\\s*(\\d{1,2})[:.](\\d{2})");
    private static final Pattern RELATIV = Pattern.compile(
            "(?i)(?:innerhalb|binnen)\\s+(?:von\\s+)?(eines|einer|einem|\\d{1,3}|zwei|drei|vier|sechs)\\s+(tag|tagen|woche|wochen|monats|monat|monaten)");
    private static final Map<String, Integer> ZAHLWORT = Map.of("eines", 1, "einer", 1, "einem", 1, "zwei", 2, "drei", 3,
            "vier", 4, "sechs", 6);

    private Fristerkennung() {
    }

    public static List<Frist> finde(String text, LocalDate erfasst) {
        if (text == null) return List.of();
        String t = text.replaceAll("\\s+", " ");
        var fristen = new ArrayList<Frist>();
        Set<String> gesehen = new HashSet<>();

        Matcher m = DATUM.matcher(t);
        while (m.find()) {
            LocalDate datum = datum(m);
            if (datum == null || datum.isBefore(erfasst.minusDays(30)) || datum.isAfter(erfasst.plusYears(10))) continue;
            String davor = t.substring(Math.max(0, m.start() - 60), m.start()).toLowerCase(Locale.GERMAN);
            String danach = t.substring(m.end(), Math.min(t.length(), m.end() + 30));
            if (davor.matches(".*(geburt|geb\\.|eintritt|ausgestellt|datum:?\\s*)$")) continue;
            Matcher uhr = UHRZEIT.matcher(danach);
            LocalTime uhrzeit = uhr.find() ? uhrzeit(uhr.group(1), uhr.group(2)) : null;
            Fristart art = art(davor, danach.toLowerCase(Locale.GERMAN), uhrzeit != null);
            if (art == null) continue;
            if (gesehen.add(datum + "/" + art)) {
                fristen.add(new Frist(datum, art == Fristart.TERMIN ? uhrzeit : null, art, ausschnitt(t, m.start(), m.end()), false));
            }
        }

        Matcher r = RELATIV.matcher(t);
        while (r.find()) {
            String zahl = r.group(1).toLowerCase(Locale.GERMAN);
            int n = ZAHLWORT.containsKey(zahl) ? ZAHLWORT.get(zahl) : Integer.parseInt(zahl);
            String einheit = r.group(2).toLowerCase(Locale.GERMAN);
            LocalDate datum = einheit.startsWith("tag") ? erfasst.plusDays(n)
                    : einheit.startsWith("woche") ? erfasst.plusWeeks(n) : erfasst.plusMonths(n);
            String satz = ausschnitt(t, r.start(), r.end());
            Fristart art = satz.toLowerCase(Locale.GERMAN).matches(".*(zahl|bezahl|überweis).*") ? Fristart.ZAHLUNG : Fristart.FRIST;
            if (gesehen.add(datum + "/" + art)) fristen.add(new Frist(datum, null, art, satz, true));
        }
        return fristen;
    }

    private static Fristart art(String davor, String danach, boolean mitUhrzeit) {
        if ((davor + " " + danach).contains("kündig") || danach.startsWith(" kündbar")) return Fristart.KUENDIGUNG;
        if (davor.matches(".*(zahlbar|fällig|überweis|zahlungsziel|zu zahlen|bezahlen|begleichen|abbuchung|eingang).*")) return Fristart.ZAHLUNG;
        if (mitUhrzeit || davor.matches(".*(termin|vorsprache|untersuchung|sprechstunde).*")) return Fristart.TERMIN;
        if (davor.matches(".*(frist|spätestens|bis zum|bis spätestens|einreichen|einzureichen|vorzulegen|vorlegen|gültig bis|\\bbis)\\s*(am|zum)?\\s*$")
                || davor.matches(".*(frist|spätestens|einreichen|einzureichen|vorlegen|vorzulegen).*")) {
            return Fristart.FRIST;
        }
        return null;
    }

    private static LocalDate datum(Matcher m) {
        try {
            if (m.group(1) != null) {
                int jahr = Integer.parseInt(m.group(3));
                if (jahr < 100) jahr += 2000;
                return LocalDate.of(jahr, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            }
            return LocalDate.of(Integer.parseInt(m.group(6)), MONATE.get(m.group(5).toLowerCase(Locale.GERMAN)), Integer.parseInt(m.group(4)));
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }

    private static LocalTime uhrzeit(String h, String min) {
        try {
            return LocalTime.of(Integer.parseInt(h), Integer.parseInt(min));
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Der Satz um die Fundstelle (gekürzt), als Beschreibung. */
    private static String ausschnitt(String t, int von, int bis) {
        int anfang = Math.max(0, von - 70), ende = Math.min(t.length(), bis + 50);
        int satzAnfang = Math.max(t.lastIndexOf(". ", von - 1), t.lastIndexOf("! ", von - 1));
        if (satzAnfang >= anfang) anfang = satzAnfang + 2;
        int satzEnde = t.indexOf(". ", bis);
        if (satzEnde >= 0 && satzEnde < ende) ende = satzEnde + 1;
        return (anfang > 0 ? "… " : "") + t.substring(anfang, ende).strip() + (ende < t.length() ? " …" : "");
    }
}
