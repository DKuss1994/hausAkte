package de.hausakte.processing.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ergebnis der Seitenausrichtungs-Erkennung von Tesseract (OSD). */
public record Ausrichtung(int drehungImUhrzeigersinn, double sicherheit) {

    static final double MIN_SICHERHEIT = 2.0;
    private static final Pattern DREHUNG = Pattern.compile("Rotate:\\s*(\\d+)");
    private static final Pattern SICHERHEIT = Pattern.compile("Orientation confidence:\\s*([\\d.]+)");

    public static Ausrichtung ausOsd(String ausgabe) {
        Matcher d = DREHUNG.matcher(ausgabe);
        Matcher s = SICHERHEIT.matcher(ausgabe);
        if (!d.find() || !s.find()) return new Ausrichtung(0, 0);
        return new Ausrichtung(Integer.parseInt(d.group(1)), Double.parseDouble(s.group(1)));
    }

    public boolean sollDrehen() {
        return drehungImUhrzeigersinn != 0 && sicherheit >= MIN_SICHERHEIT;
    }
}
