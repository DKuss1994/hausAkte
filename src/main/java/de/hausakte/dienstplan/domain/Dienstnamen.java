package de.hausakte.dienstplan.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Bekannte Dienst- und Auftragsnamen. Ordnet OCR-Lesungen mit kleinen Fehlern („Nachtsehieht 1“) dem richtigen
 * Namen zu. Später lernt die Liste aus Korrekturen dazu (Schnitt 9).
 */
public class Dienstnamen {

    private final List<String> namen;

    public Dienstnamen(List<String> namen) {
        this.namen = List.copyOf(namen);
    }

    public boolean istLeer() {
        return namen.isEmpty();
    }

    public Optional<String> finde(String gelesen) {
        if (gelesen == null) return Optional.empty();
        String text = normal(gelesen);
        String bester = null;
        int besterAbstand = Integer.MAX_VALUE;
        for (String name : namen) {
            String n = normal(name);
            int erlaubt = n.length() / 4;
            int abstand = Integer.MAX_VALUE;
            for (int laenge = Math.max(1, n.length() - erlaubt); laenge <= Math.min(text.length(), n.length() + erlaubt); laenge++) {
                abstand = Math.min(abstand, levenshtein(text.substring(0, laenge), n));
            }
            boolean besser = abstand < besterAbstand || (abstand == besterAbstand && bester != null && name.length() > bester.length());
            if (abstand <= erlaubt && besser) {
                bester = name;
                besterAbstand = abstand;
            }
        }
        return Optional.ofNullable(bester);
    }

    private static String normal(String s) {
        return s.strip().replaceAll("\\s+", " ").toLowerCase(Locale.GERMAN);
    }

    static int levenshtein(String a, String b) {
        int[] vorher = new int[b.length() + 1], aktuell = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) vorher[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            aktuell[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int kosten = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                aktuell[j] = Math.min(Math.min(aktuell[j - 1] + 1, vorher[j] + 1), vorher[j - 1] + kosten);
            }
            int[] t = vorher;
            vorher = aktuell;
            aktuell = t;
        }
        return vorher[b.length()];
    }
}
