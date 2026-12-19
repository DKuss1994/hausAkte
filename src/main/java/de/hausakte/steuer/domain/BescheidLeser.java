package de.hausakte.steuer.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest einen (gescannten) Einkommensteuerbescheid: Jahr, Bescheiddatum, festgesetzte Steuer, Erstattung/Nachzahlung,
 * zu versteuerndes Einkommen und die Erläuterungen des Finanzamts – und berechnet die Einspruchsfrist.
 */
public final class BescheidLeser {

    public enum Art { INFO, KEINE_WIRKUNG, ABWEICHUNG }

    public record Hinweis(Art art, String text, String erklaerung) {
    }

    /** @param erstattung positiv = Erstattung, negativ = Nachzahlung (Cent) */
    public record Bescheid(int jahr, LocalDate datum, Long einkommensteuer, Long soli, Long erstattung, Long zvE,
                           boolean vorlaeufig, List<Hinweis> hinweise) {
        public Optional<LocalDate> einspruchsfrist() {
            return datum == null ? Optional.empty() : Optional.of(BescheidLeser.einspruchsfrist(datum));
        }
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Pattern KOPF = Pattern.compile("(?is)bescheid.{0,80}?f[üu]r\\s+(20\\d\\d)\\s+[üu]ber.{0,80}?einkommensteuer");
    private static final Pattern VOM = Pattern.compile("(?i)einkommensteuer[^\\n]{0,60}?vom\\s+(\\d{2}\\.\\d{2}\\.20\\d\\d)");
    private static final Pattern DATUM = Pattern.compile("\\b(\\d{2}\\.\\d{2}\\.20\\d\\d)\\b");
    private static final Pattern BETRAG = Pattern.compile("(-?[—–-]?\\d{1,3}(?:[.,]\\d{3})*[.,]\\d{2})(?!\\d)");
    private static final Pattern FESTGESETZT = Pattern.compile("(?i)festgesetzt\\s+werden([^\\n]*)");
    private static final Pattern ZU_VIEL = Pattern.compile("(?i)(zu\\s+viel\\s+gezahlt|erstattet\\s+werden)([^\\n]*)");
    private static final Pattern NACHZAHLUNG = Pattern.compile("(?i)(noch\\s+zu\\s+zahlen|nachzuzahlen|zu\\s+wenig\\s+gezahlt)([^\\n]*)");
    private static final Pattern ZVE = Pattern.compile("(?i)zu\\s+versteuernde[sn]?[\\W_]{0,3}einkommen[\\W_]{0,5}(\\d{1,3}(?:\\.\\d{3})*)\\b");

    private BescheidLeser() {
    }

    public static boolean istBescheid(String text) {
        return text != null && KOPF.matcher(text).find() && text.toLowerCase(Locale.ROOT).contains("festgesetzt");
    }

    public static Optional<Bescheid> lies(String text) {
        if (!istBescheid(text)) return Optional.empty();
        Matcher k = KOPF.matcher(text);
        k.find();
        int jahr = Integer.parseInt(k.group(1));
        LocalDate datum = null;
        Matcher v = VOM.matcher(text);
        if (v.find()) datum = LocalDate.parse(v.group(1), TAG);
        else {
            Matcher d = DATUM.matcher(text.substring(0, Math.min(text.length(), 600))); // Kopf: Datum oben rechts
            if (d.find()) datum = LocalDate.parse(d.group(1), TAG);
        }
        Long est = null, soli = null;
        Matcher f = FESTGESETZT.matcher(text);
        if (f.find()) {
            var b = betraege(f.group(1));
            if (!b.isEmpty()) est = b.get(0);
            if (b.size() > 1) soli = b.get(1);
        }
        Long erstattung = null;
        Matcher n = NACHZAHLUNG.matcher(text);
        Matcher z = ZU_VIEL.matcher(text);
        if (z.find() && !betraege(z.group(2)).isEmpty()) erstattung = Math.abs(betraege(z.group(2)).getLast());
        else if (n.find() && !betraege(n.group(2)).isEmpty()) erstattung = -Math.abs(betraege(n.group(2)).getLast());
        Long zvE = null;
        Matcher e = ZVE.matcher(text);
        if (e.find()) zvE = Long.parseLong(e.group(1).replace(".", "")) * 100;
        boolean vorlaeufig = text.toLowerCase(Locale.ROOT).contains("vorläufig");
        return Optional.of(new Bescheid(jahr, datum, est, soli, erstattung, zvE, vorlaeufig, hinweise(text)));
    }

    /** Erläuterungen: Absätze zwischen „Erläuterungen“ und der Rechtsbehelfsbelehrung, eingeordnet nach Bedeutung. */
    static List<Hinweis> hinweise(String text) {
        int start = text.indexOf("Erläuterungen");
        if (start < 0) return List.of();
        int ende = text.length();
        for (String m : List.of("Rechtsbehelfsbelehrung", "Rechtsbehelf", "Bescheid für")) {
            int i = text.indexOf(m, start + 15);
            if (i > 0) ende = Math.min(ende, i);
        }
        var liste = new ArrayList<Hinweis>();
        for (String absatz : text.substring(start + "Erläuterungen".length(), ende).split("\\n\\s*\\n")) {
            String a = bereinigen(absatz);
            if (a.length() < 40) continue;
            String k = a.toLowerCase(Locale.ROOT);
            if (k.contains("elektronischen übermittlung bereitgestellt") || k.contains("authentifizierter form")) continue;
            if (k.contains("pauschbetrag für werbungskosten") && k.contains("höher")) {
                liste.add(new Hinweis(Art.KEINE_WIRKUNG, a, "Die angegebenen Werbungskosten lagen unter dem Pauschbetrag (2026: 1 230 €) – "
                        + "sie haben sich nicht ausgewirkt. Sammeln lohnt erst, wenn Fahrtkosten und Arbeitsmittel zusammen darüber liegen."));
            } else if (k.contains("sonstige vorsorgeaufwendungen") || k.contains("höchstbetrag")) {
                liste.add(new Hinweis(Art.KEINE_WIRKUNG, a, "Haftpflicht- und Zusatzversicherungen wirken sich wegen des Höchstbetrags meist nicht aus."));
            } else if (k.contains("vorläufig")) {
                liste.add(new Hinweis(Art.INFO, a, "Vorläufig wegen anhängiger Gerichtsverfahren – üblich, kein Handlungsbedarf."));
            } else if (k.contains("abweich") || k.contains("nicht berücksichtigt") || k.contains("nicht anerkannt") || k.contains("gekürzt")
                    || k.contains("nicht abgezogen") || k.contains("nicht als")) {
                liste.add(new Hinweis(Art.ABWEICHUNG, a, "Das Finanzamt ist von der Erklärung abgewichen – prüfen, ob ein Einspruch lohnt."));
            } else {
                liste.add(new Hinweis(Art.INFO, a, null));
            }
        }
        return liste;
    }

    /** OCR-Rauschen entfernen: Zeilenumbrüche, einzelne Störzeichen, doppelte Leerzeichen. */
    static String bereinigen(String absatz) {
        String a = absatz.replace('\n', ' ').replaceAll("[„“\"|©»«’‘_*]", " ").replaceAll("(?<=\\s)[;:.,a-zA-Z](?=\\s)", " ")
                .replaceAll("\\s+", " ").strip();
        return a.replaceAll("\\s+([.,;:])", "$1");
    }

    static List<Long> betraege(String zeile) {
        var liste = new ArrayList<Long>();
        Matcher m = BETRAG.matcher(zeile);
        while (m.find()) {
            String b = m.group(1).replaceAll("[—–]", "-");
            boolean minus = b.startsWith("-");
            b = b.replace("-", "");
            String ganz = b.substring(0, b.length() - 3).replace(".", "").replace(",", "");
            long cent = Long.parseLong(ganz) * 100 + Long.parseLong(b.substring(b.length() - 2));
            liste.add(minus ? -cent : cent);
        }
        return liste;
    }

    /**
     * Einspruchsfrist (§ 355 AO: ein Monat ab Bekanntgabe). Bekanntgabe bei Postversand am vierten Tag nach dem
     * Bescheiddatum (§ 122 Abs. 2 Nr. 1 AO ab 2025), fällt der auf ein Wochenende: nächster Werktag. Fristende am
     * Wochenende: nächster Werktag (§ 108 Abs. 3 AO). Feiertage sind nicht berücksichtigt – im Zweifel früher einlegen.
     */
    public static LocalDate einspruchsfrist(LocalDate bescheiddatum) {
        return werktag(werktag(bescheiddatum.plusDays(4)).plusMonths(1));
    }

    private static LocalDate werktag(LocalDate d) {
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.plusDays(1);
        return d;
    }
}
