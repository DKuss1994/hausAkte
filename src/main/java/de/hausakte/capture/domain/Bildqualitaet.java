package de.hausakte.capture.domain;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Schnelle Prüfung eines Handyfotos, solange man noch vor dem Blatt steht: unscharf, zu dunkel, überbelichtet,
 * zu klein? Gemessen wird an einer auf {@value #PRUEFKANTE} px verkleinerten Graustufenfassung.
 */
public final class Bildqualitaet {

    public static final String UNSCHARF = "Unscharf – bitte ruhig halten und nochmal aufnehmen.";
    public static final String DUNKEL = "Zu dunkel – bitte mehr Licht oder Blitz.";
    public static final String HELL = "Überbelichtet – Spiegelung oder zu viel Licht, bitte etwas schräger aufnehmen.";
    public static final String KLEIN = "Auflösung zu gering – bitte näher heran oder mit der normalen Kamera aufnehmen.";

    static final int PRUEFKANTE = 1000;
    /** Kürzere Kante des Originals: A4 mit ca. 150 dpi. */
    static final int MIN_KANTE = 1200;
    static final double MIN_SCHAERFE = 150;
    static final int DUNKEL_GRENZE = 90;
    static final double UEBERBELICHTET_ANTEIL = 0.6;

    private Bildqualitaet() {
    }

    /** Ergebnis der Prüfung; leer = in Ordnung. Zusätzlich die Messwerte zur Einstellung der Grenzen. */
    public record Pruefung(List<String> hinweise, double schaerfe, int helligkeit, double ueberbelichtet) {
        public boolean inOrdnung() {
            return hinweise.isEmpty();
        }
    }

    /**
     * @param bild        das Foto (gern schon verkleinert)
     * @param breite      Breite des Originals in px (0 = unbekannt, dann zählt {@code bild})
     * @param hoehe       Höhe des Originals in px
     */
    public static Pruefung pruefe(BufferedImage bild, int breite, int hoehe) {
        int[][] grau = graustufen(bild);
        double schaerfe = laplaceVarianz(grau);
        int hell = perzentil(grau, 0.9);
        double ueber = anteilAb(grau, 250);

        var hinweise = new ArrayList<String>();
        if (hell < DUNKEL_GRENZE) hinweise.add(DUNKEL);
        if (ueber > UEBERBELICHTET_ANTEIL) hinweise.add(HELL);
        if (schaerfe < MIN_SCHAERFE && hinweise.isEmpty()) hinweise.add(UNSCHARF);
        int kante = breite > 0 && hoehe > 0 ? Math.min(breite, hoehe) : Math.min(bild.getWidth(), bild.getHeight());
        if (kante < MIN_KANTE) hinweise.add(KLEIN);
        return new Pruefung(List.copyOf(hinweise), Math.round(schaerfe * 10) / 10.0, hell, Math.round(ueber * 1000) / 1000.0);
    }

    private static int[][] graustufen(BufferedImage bild) {
        double faktor = Math.min(1.0, (double) PRUEFKANTE / Math.max(bild.getWidth(), bild.getHeight()));
        int b = Math.max(1, (int) Math.round(bild.getWidth() * faktor));
        int h = Math.max(1, (int) Math.round(bild.getHeight() * faktor));
        BufferedImage klein = bild;
        if (faktor < 1.0) {
            klein = new BufferedImage(b, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = klein.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(bild, 0, 0, b, h, null);
            g.dispose();
        }
        int[][] grau = new int[h][b];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < b; x++) {
                int rgb = klein.getRGB(x, y);
                grau[y][x] = (((rgb >> 16) & 0xff) * 299 + ((rgb >> 8) & 0xff) * 587 + (rgb & 0xff) * 114) / 1000;
            }
        }
        return grau;
    }

    private static double laplaceVarianz(int[][] g) {
        int h = g.length, b = g[0].length;
        if (h < 3 || b < 3) return 0;
        double summe = 0, quadrate = 0;
        long n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < b - 1; x++) {
                int l = g[y - 1][x] + g[y + 1][x] + g[y][x - 1] + g[y][x + 1] - 4 * g[y][x];
                summe += l;
                quadrate += (double) l * l;
                n++;
            }
        }
        double mittel = summe / n;
        return quadrate / n - mittel * mittel;
    }

    private static int perzentil(int[][] g, double anteil) {
        long[] histogramm = new long[256];
        long n = 0;
        for (int[] zeile : g) {
            for (int v : zeile) {
                histogramm[v]++;
                n++;
            }
        }
        long ziel = (long) Math.ceil(n * anteil), bisher = 0;
        for (int v = 0; v < 256; v++) {
            bisher += histogramm[v];
            if (bisher >= ziel) return v;
        }
        return 255;
    }

    private static double anteilAb(int[][] g, int grenze) {
        long treffer = 0, n = 0;
        for (int[] zeile : g) {
            for (int v : zeile) {
                if (v >= grenze) treffer++;
                n++;
            }
        }
        return (double) treffer / n;
    }
}
