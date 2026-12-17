package de.hausakte.processing.domain;

import de.hausakte.processing.Wort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Eine OCR-Lesung einer Seite mit einer bestimmten Bildvariante und einem Seitenmodus (psm). */
public record OcrLesung(String variante, int psm, List<Wort> woerter) {

    public OcrLesung {
        woerter = List.copyOf(woerter);
    }

    public static OcrLesung ausTsv(String variante, int psm, List<Wort> woerter) {
        return new OcrLesung(variante, psm, woerter);
    }

    /** Liest die TSV-Ausgabe von {@code tesseract … tsv}; nur Zeilen der Ebene 5 (Wörter) mit Inhalt. */
    public static OcrLesung ausTsv(String variante, int psm, String tsv) {
        var woerter = new ArrayList<Wort>();
        for (String zeile : tsv.split("\n")) {
            String[] f = zeile.split("\t", -1);
            if (f.length < 11 || !"5".equals(f[0])) continue;
            String text = f.length > 11 ? f[11].strip() : "";
            double konfidenz = Double.parseDouble(f[10].replace(',', '.'));
            if (text.isEmpty() || konfidenz < 0) continue;
            woerter.add(new Wort(text, konfidenz, zahl(f[6]), zahl(f[7]), zahl(f[8]), zahl(f[9]),
                    zahl(f[2]), zahl(f[3]), zahl(f[4])));
        }
        return new OcrLesung(variante, psm, woerter);
    }

    /** Text zeilenweise; zwischen Blöcken eine Leerzeile. */
    public String text() {
        var sb = new StringBuilder();
        Wort vorher = null;
        for (Wort w : woerter) {
            if (vorher != null) {
                if (w.block() != vorher.block()) sb.append("\n\n");
                else if (w.absatz() != vorher.absatz() || w.zeile() != vorher.zeile()) sb.append('\n');
                else sb.append(' ');
            }
            sb.append(w.text());
            vorher = w;
        }
        return sb.toString();
    }

    /** Mittlere Konfidenz, gewichtet nach Zeichenzahl (0–100). */
    public double mittlereKonfidenz() {
        int zeichen = woerter.stream().mapToInt(w -> w.text().length()).sum();
        if (zeichen == 0) return 0;
        return woerter.stream().mapToDouble(w -> w.konfidenz() * w.text().length()).sum() / zeichen;
    }

    /** Bewertung: Anzahl sicher erkannter Zeichen (Konfidenz × Länge). Bevorzugt vollständige UND sichere Lesungen. */
    double punkte() {
        return woerter.stream().mapToDouble(w -> w.konfidenz() / 100.0 * w.text().length()).sum();
    }

    public static OcrLesung beste(List<OcrLesung> lesungen) {
        return lesungen.stream().max(Comparator.comparingDouble(OcrLesung::punkte))
                .orElseThrow(() -> new IllegalArgumentException("Keine Lesung vorhanden."));
    }

    /** Eine Textzeile einer Lesung mit ihrem Rechteck. */
    private record Zeile(List<Wort> woerter, int oben, int unten, int links, int rechts, double punkte) {

        static Zeile aus(List<Wort> woerter) {
            return new Zeile(woerter,
                    woerter.stream().mapToInt(Wort::oben).min().orElse(0),
                    woerter.stream().mapToInt(w -> w.oben() + w.hoehe()).max().orElse(0),
                    woerter.stream().mapToInt(Wort::links).min().orElse(0),
                    woerter.stream().mapToInt(w -> w.links() + w.breite()).max().orElse(0),
                    woerter.stream().mapToDouble(w -> w.konfidenz() / 100.0 * w.text().length()).sum());
        }

        boolean selbeHoehe(Zeile andere) {
            int ueberlappung = Math.min(unten, andere.unten) - Math.max(oben, andere.oben);
            return ueberlappung > 0.5 * Math.min(unten - oben, andere.unten - andere.oben);
        }

        boolean ueberschneidet(Zeile andere) {
            return selbeHoehe(andere) && Math.min(rechts, andere.rechts) > Math.max(links, andere.links);
        }
    }

    /**
     * Kombiniert mehrere Lesungen derselben Seite (gleiche Bildgeometrie): je Bereich gewinnt die Zeile mit den
     * meisten sicher erkannten Zeichen. So ergänzen sich Varianten, die verschiedene Stellen gut lesen.
     */
    public static OcrLesung kombiniert(List<OcrLesung> lesungen) {
        var alle = new ArrayList<Zeile>();
        for (OcrLesung lesung : lesungen) alle.addAll(lesung.zeilen());
        alle.sort(Comparator.comparingDouble(Zeile::punkte).reversed());
        var gewaehlt = new ArrayList<Zeile>();
        for (Zeile kandidat : alle) {
            if (gewaehlt.stream().noneMatch(kandidat::ueberschneidet)) gewaehlt.add(kandidat);
        }
        gewaehlt.sort(Comparator.comparingInt(Zeile::oben));

        // Zeilen auf gleicher Höhe (z. B. Tabellenspalten) zu einer Ausgabezeile zusammenfassen
        var woerter = new ArrayList<Wort>();
        int zeilenNr = 0;
        for (int i = 0; i < gewaehlt.size(); ) {
            Zeile erste = gewaehlt.get(i);
            var reihe = new ArrayList<Zeile>();
            while (i < gewaehlt.size() && gewaehlt.get(i).selbeHoehe(erste)) reihe.add(gewaehlt.get(i++));
            reihe.sort(Comparator.comparingInt(Zeile::links));
            zeilenNr++;
            for (Zeile z : reihe) {
                for (Wort w : z.woerter()) {
                    woerter.add(new Wort(w.text(), w.konfidenz(), w.links(), w.oben(), w.breite(), w.hoehe(), 1, 1, zeilenNr));
                }
            }
        }
        return new OcrLesung("kombiniert", 0, woerter);
    }

    private List<Zeile> zeilen() {
        var zeilen = new ArrayList<Zeile>();
        var aktuell = new ArrayList<Wort>();
        Wort vorher = null;
        for (Wort w : woerter) {
            if (vorher != null && (w.block() != vorher.block() || w.absatz() != vorher.absatz() || w.zeile() != vorher.zeile())) {
                zeilen.add(Zeile.aus(aktuell));
                aktuell = new ArrayList<>();
            }
            aktuell.add(w);
            vorher = w;
        }
        if (!aktuell.isEmpty()) zeilen.add(Zeile.aus(aktuell));
        return zeilen;
    }

    private static int zahl(String text) {
        return Integer.parseInt(text.strip());
    }
}
