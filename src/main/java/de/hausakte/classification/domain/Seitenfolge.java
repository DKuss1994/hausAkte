package de.hausakte.classification.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gehört Foto B zum Foto A davor (Folgeseite desselben Dokuments)? Nur bei klaren Hinweisen wird zusammengeführt;
 * ohne Hinweise bleiben Fotos getrennt, bei schwachen oder widersprüchlichen Hinweisen wird nachgefragt.
 */
public final class Seitenfolge {

    public enum Stufe { ZUSAMMEN, GETRENNT, UNSICHER }

    public record Urteil(Stufe stufe, List<String> gruende) {
    }

    private static final Pattern SEITE = Pattern.compile("(?i)(?<!\\p{L})(?:seite|blatt)\\s*(\\d{1,2})(?:\\s*(?:von|/)\\s*(\\d{1,2}))?");
    private static final Pattern STRICH = Pattern.compile("(?<![\\d\\p{L}-])[-–]\\s*(\\d{1,2})\\s*[-–](?![\\d\\p{L}])");
    private static final Pattern NUMMER = Pattern.compile("(?i)(?:aktenzeichen|az\\.?|mein zeichen|ihr zeichen|kunden(?:nummer|-?nr\\.?)"
            + "|rechnungs(?:nummer|-?nr\\.?)|vertrags(?:nummer|-?nr\\.?)|versicherungs(?:nummer|schein-?nr\\.?|-?nr\\.?)"
            + "|mitglieds(?:nummer|-?nr\\.?)|referenz(?:nummer)?)\\s*:?\\s*([A-Z0-9][A-Z0-9/-]{3,})");
    private static final Pattern BRIEFANFANG = Pattern.compile("(?i)sehr geehrte|guten tag|hallo|liebe[rs]? ");
    private static final Pattern DATUM = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\.\\d{4}");

    private Seitenfolge() {
    }

    public static Urteil pruefe(String textA, String textB, String artA, String artB) {
        String a = textA == null ? "" : textA, b = textB == null ? "" : textB;
        int punkte = 0;
        boolean widerspruch = false;
        var gruende = new ArrayList<String>();

        Optional<Integer> sa = seitenzahl(a), sb = seitenzahl(b);
        if (sb.isPresent()) {
            if (sb.get() == 1) {
                punkte -= 4;
                gruende.add("zweites Foto beginnt mit Seite 1");
            } else if (sa.isPresent() && sb.get() == sa.get() + 1) {
                punkte += 4;
                gruende.add("Seite " + sb.get() + " folgt auf Seite " + sa.get());
            } else if (sa.isPresent()) {
                widerspruch = true;
                gruende.add("Seitenzahlen passen nicht (Seite " + sa.get() + " → Seite " + sb.get() + ")");
            } else {
                punkte += 3;
                gruende.add("Folgeseite (Seite " + sb.get() + ")");
            }
        }
        var nummernA = nummern(a);
        Set<String> gemeinsam = new HashSet<>(nummernA.keySet());
        gemeinsam.retainAll(nummern(b).keySet());
        if (!gemeinsam.isEmpty()) {
            punkte += 2;
            gruende.add("gleiche Nummer " + String.join(", ", gemeinsam.stream().map(nummernA::get).sorted().toList()));
        }
        String anfangB = b.substring(0, Math.min(400, b.length()));
        if (BRIEFANFANG.matcher(anfangB).find() && DATUM.matcher(anfangB).find()) {
            punkte -= 2;
            gruende.add("zweites Foto sieht aus wie ein neuer Briefanfang");
        }
        if (artA != null && artB != null && !artA.equals(artB)) {
            punkte -= 4;
            gruende.add("verschiedene Dokumentarten");
        }

        Stufe stufe = widerspruch ? Stufe.UNSICHER : punkte >= 3 ? Stufe.ZUSAMMEN : punkte <= 0 ? Stufe.GETRENNT : Stufe.UNSICHER;
        return new Urteil(stufe, gruende);
    }

    public static Optional<Integer> seitenzahl(String text) {
        Matcher m = SEITE.matcher(text);
        if (m.find()) return Optional.of(Integer.parseInt(m.group(1)));
        Matcher s = STRICH.matcher(text);
        return s.find() ? Optional.of(Integer.parseInt(s.group(1))) : Optional.empty();
    }

    /** Beschriftete Nummern: angeglichen (für den Vergleich trotz OCR-Verwechslungen) → wie gelesen. */
    private static java.util.Map<String, String> nummern(String text) {
        var ergebnis = new java.util.HashMap<String, String>();
        Matcher m = NUMMER.matcher(text);
        while (m.find()) ergebnis.putIfAbsent(PersonErkennung.ocrNormal(m.group(1)), m.group(1));
        return ergebnis;
    }
}
