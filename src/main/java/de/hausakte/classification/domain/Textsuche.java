package de.hausakte.classification.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** Suche im OCR-Text: unabhängig von Groß-/Kleinschreibung und Leerraum, lange Begriffe tippfehlertolerant. */
final class Textsuche {

    private Textsuche() {
    }

    static String normal(String text) {
        return text == null ? "" : text.toLowerCase(Locale.GERMAN).replaceAll("\\s+", " ").strip();
    }

    /** Kurze Begriffe (unter 6 Zeichen) nur als ganzes Wort; ab 12 Zeichen dürfen 2 Zeichen abweichen. */
    static boolean enthaelt(String normalerText, String begriff) {
        String b = normal(begriff);
        if (b.isEmpty()) return false;
        if (b.length() < 6) {
            return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(b) + "(?![\\p{L}\\p{N}])").matcher(normalerText).find();
        }
        if (normalerText.contains(b)) return true;
        if (b.length() < 12) return false;
        for (int i = 0; i < normalerText.length(); i++) {
            if (i > 0 && Character.isLetterOrDigit(normalerText.charAt(i - 1))) continue; // nur an Wortanfängen
            for (int laenge = b.length() - 1; laenge <= b.length() + 1; laenge++) {
                if (i + laenge > normalerText.length()) break;
                if (abstand(normalerText.substring(i, i + laenge), b) <= 2) return true;
            }
        }
        return false;
    }

    static int abstand(String a, String b) {
        int[] vorher = new int[b.length() + 1], aktuell = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) vorher[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            aktuell[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                aktuell[j] = Math.min(Math.min(aktuell[j - 1] + 1, vorher[j] + 1), vorher[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            int[] t = vorher;
            vorher = aktuell;
            aktuell = t;
        }
        return vorher[b.length()];
    }
}
