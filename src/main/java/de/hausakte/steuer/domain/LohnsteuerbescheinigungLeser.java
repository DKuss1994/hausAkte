package de.hausakte.steuer.domain;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest die für die Steuererklärung wichtigen Zeilen aus dem OCR-Text eines „Ausdrucks der elektronischen
 * Lohnsteuerbescheinigung“. Beträge stehen je Zeile ganz rechts, oft als „24.885 | 14“ (Euro | Cent) oder „14.870,00“.
 */
public final class LohnsteuerbescheinigungLeser {

    public enum Feld {
        BRUTTO("Zeile 3 Bruttoarbeitslohn"), LOHNSTEUER("Zeile 4 Lohnsteuer"), SOLI("Zeile 5 Solidaritätszuschlag"),
        KIRCHENSTEUER("Zeile 6 Kirchensteuer"), LOHNERSATZ("Zeile 15 Lohnersatzleistungen"),
        RV_ARBEITGEBER("Zeile 22a Arbeitgeberanteil Rentenversicherung"), RV_ARBEITNEHMER("Zeile 23a Arbeitnehmeranteil Rentenversicherung"),
        KV("Zeile 25 Krankenversicherung"), PV("Zeile 26 Pflegeversicherung"), AV("Zeile 27 Arbeitslosenversicherung");

        public final String zeile;

        Feld(String zeile) {
            this.zeile = zeile;
        }
    }

    public record Ergebnis(Optional<Integer> jahr, Map<Feld, Long> werte) {
        public long wert(Feld f) {
            return werte.getOrDefault(f, 0L);
        }
    }

    private record Regel(Feld feld, Pattern zeile) {
    }

    private static final List<Regel> REGELN = List.of(
            new Regel(Feld.BRUTTO, Pattern.compile("bruttoarbeitslohn")),
            new Regel(Feld.LOHNSTEUER, Pattern.compile("einbehaltene\\s+lohnsteuer")),
            new Regel(Feld.SOLI, Pattern.compile("einbehaltener\\s+solidarit")),
            new Regel(Feld.KIRCHENSTEUER, Pattern.compile("kirchensteuer\\s+des\\W*arbeitnehmers")),
            new Regel(Feld.LOHNERSATZ, Pattern.compile("progressionsvorbehalt")),
            new Regel(Feld.RV_ARBEITGEBER, Pattern.compile("(^|\\s)22\\.?\\s.*rentenversicherung|arbeitgeber.*gesetzl\\.?\\s*rentenversicherung")),
            new Regel(Feld.RV_ARBEITNEHMER, Pattern.compile("(^|\\s)23\\.?\\s.*rentenversicherung|arbeitnehmer.*gesetzl\\.?\\s*rentenversicherung")),
            new Regel(Feld.KV, Pattern.compile("arbeitnehmerbeitr\\S*\\s+zur\\s+gesetzl\\S*\\s+krankenversich")),
            new Regel(Feld.PV, Pattern.compile("arbeitnehmerbeitr\\S*\\s+zur\\s+(sozialen|gesetzl\\S*)\\s+pflegeversich")),
            new Regel(Feld.AV, Pattern.compile("arbeitnehmerbeitr\\S*\\s+zur\\s+arbeitslosenversich")));

    /** Betrag: „24.885 | 14“, „2531| 73“, „14.870,00“, „49706.69“, „0! 00“, „330 75“. */
    private static final Pattern BETRAG = Pattern.compile("(?<![\\d.,])(\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:\\s*[,|!.]\\s*| +)(\\d{2})(?![\\d.,])");
    private static final Pattern JAHR = Pattern.compile("(?i)lohnsteuerbescheinigung\\s+f[üu]r\\s+(20\\d\\d)");
    private static final Pattern SENDEDATUM = Pattern.compile("(?i)sendedatum:?\\s*\\d{1,2}\\.\\d{1,2}\\.(20\\d\\d)");
    private static final Pattern NEUE_ZEILE = Pattern.compile("^\\W*\\d{1,2}[a-c]?[.,]\\s?\\D");

    private LohnsteuerbescheinigungLeser() {
    }

    public static boolean istLohnsteuerbescheinigung(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains("bruttoarbeitslohn")
                && text.toLowerCase(Locale.ROOT).contains("lohnsteuer");
    }

    public static Ergebnis lies(String text) {
        var werte = new EnumMap<Feld, Long>(Feld.class);
        if (text == null) return new Ergebnis(Optional.empty(), werte);
        String[] zeilen = text.split("\\R");
        for (int i = 0; i < zeilen.length; i++) {
            String z = zeilen[i].toLowerCase(Locale.ROOT);
            // Beschriftungen gehen oft über zwei Zeilen („25. Arbeitnehmerbeiträge zur gesetzlichen“ / „Krankenversicherung 3852.22“)
            String mitNaechster = i + 1 < zeilen.length ? z + " " + zeilen[i + 1].toLowerCase(Locale.ROOT) : z;
            for (Regel r : REGELN) {
                if (werte.containsKey(r.feld())) continue;
                Matcher treffer = r.zeile().matcher(mitNaechster);
                if (!treffer.find() || treffer.start() >= z.length()) continue;
                Long betrag = betrag(zeilen[i]);
                // Beschriftung über zwei Zeilen: Betrag steht in der nächsten (nicht leeren) Zeile, solange keine neue Nummer beginnt
                for (int j = i + 1; betrag == null && j < Math.min(zeilen.length, i + 3); j++) {
                    if (zeilen[j].isBlank()) continue;
                    if (NEUE_ZEILE.matcher(zeilen[j]).find()) break;
                    betrag = betrag(zeilen[j]);
                }
                if (betrag != null) werte.put(r.feld(), betrag);
                break;
            }
        }
        return new Ergebnis(jahr(text), werte);
    }

    static Optional<Integer> jahr(String text) {
        Matcher m = JAHR.matcher(text);
        if (m.find()) return Optional.of(Integer.parseInt(m.group(1)));
        m = SENDEDATUM.matcher(text);
        if (m.find()) return Optional.of(Integer.parseInt(m.group(1)) - 1); // übermittelt wird im Folgejahr
        return Optional.empty();
    }

    static Long betrag(String zeile) {
        Matcher m = BETRAG.matcher(zeile);
        Long letzter = null;
        while (m.find()) letzter = Long.parseLong(m.group(1).replace(".", "")) * 100 + Long.parseLong(m.group(2));
        return letzter;
    }
}
