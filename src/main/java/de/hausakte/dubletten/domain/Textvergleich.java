package de.hausakte.dubletten.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vergleicht zwei OCR-Texte: Jaccard über Wortpaare (robust gegen einzelne OCR-Fehler) und Abgleich der Daten und Beträge
 * (dieselbe Vorlage mit anderen Daten – z. B. die Abrechnung vom Vorjahr – ist keine Dublette).
 */
public final class Textvergleich {

    public record Ergebnis(double aehnlichkeit, double zahlengleichheit, boolean istDublette) {
    }

    static final int MINDEST_WOERTER = 25;
    static final double SCHWELLE = 0.55;
    static final double ZAHLEN_SCHWELLE = 0.8;
    private static final Pattern WORT = Pattern.compile("[\\p{L}\\p{N}]{2,}");
    private static final Pattern ZAHL = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}|\\d[\\d.]*,\\d{2}");

    private Textvergleich() {
    }

    public static boolean laengePasst(int a, int b) {
        return Math.min(a, b) >= 0.7 * Math.max(a, b);
    }

    public static Ergebnis vergleiche(String a, String b) {
        if (a == null || b == null) return new Ergebnis(0, 0, false);
        List<String> wa = woerter(a), wb = woerter(b);
        if (wa.size() < MINDEST_WOERTER || wb.size() < MINDEST_WOERTER) return new Ergebnis(0, 0, false);
        double aehnlich = jaccard(paare(wa), paare(wb));
        Set<String> za = zahlen(a), zb = zahlen(b);
        double zahlen = za.isEmpty() && zb.isEmpty() ? 1.0 : jaccard(za, zb);
        return new Ergebnis(aehnlich, zahlen, aehnlich >= SCHWELLE && zahlen >= ZAHLEN_SCHWELLE);
    }

    private static List<String> woerter(String text) {
        Matcher m = WORT.matcher(text.toLowerCase(Locale.GERMAN));
        var liste = new java.util.ArrayList<String>();
        while (m.find()) liste.add(m.group());
        return liste;
    }

    private static Set<String> paare(List<String> w) {
        var s = new HashSet<String>();
        for (int i = 0; i + 1 < w.size(); i++) s.add(w.get(i) + " " + w.get(i + 1));
        return s;
    }

    private static Set<String> zahlen(String text) {
        var s = new HashSet<String>();
        Matcher m = ZAHL.matcher(text);
        while (m.find()) s.add(m.group());
        return s;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 0;
        var schnitt = new HashSet<>(a);
        schnitt.retainAll(b);
        return (double) schnitt.size() / (a.size() + b.size() - schnitt.size());
    }
}
