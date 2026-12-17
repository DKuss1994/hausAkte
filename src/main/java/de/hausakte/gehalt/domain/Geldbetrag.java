package de.hausakte.gehalt.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/** Ein Euro-Betrag in Cent (keine Rundungsfehler durch Gleitkommazahlen). */
public record Geldbetrag(long cent) implements Comparable<Geldbetrag> {

    public static final Geldbetrag NULL = new Geldbetrag(0);
    private static final Pattern DEUTSCH = Pattern.compile("-?\\d{1,3}(\\.?\\d{3})*(,\\d{1,2})?");
    private static final Pattern PUNKT_DEZIMAL = Pattern.compile("-?\\d+\\.\\d{2}");

    public static Geldbetrag cent(long cent) {
        return new Geldbetrag(cent);
    }

    /** „2.384,34“, „-627,27“; OCR-Variante „823.86“ (Punkt statt Komma) wird ebenfalls verstanden. */
    public static Geldbetrag aus(String text) {
        String t = text.strip().replace(" ", "").replace("€", "");
        BigDecimal wert;
        if (PUNKT_DEZIMAL.matcher(t).matches()) wert = new BigDecimal(t);
        else if (DEUTSCH.matcher(t).matches()) wert = new BigDecimal(t.replace(".", "").replace(',', '.'));
        else throw new IllegalArgumentException("Kein Geldbetrag: " + text);
        return new Geldbetrag(wert.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact());
    }

    public static Geldbetrag ausStundenMalSatz(String stunden, String satz, int prozent) {
        return ausDezimal(dezimal(stunden).multiply(aus(satz).alsDezimal()).multiply(BigDecimal.valueOf(prozent))
                .divide(BigDecimal.valueOf(100)));
    }

    public static Geldbetrag ausDezimal(BigDecimal euro) {
        return new Geldbetrag(euro.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact());
    }

    public BigDecimal alsDezimal() {
        return BigDecimal.valueOf(cent, 2);
    }

    public Geldbetrag plus(Geldbetrag b) {
        return new Geldbetrag(cent + b.cent);
    }

    public Geldbetrag minus(Geldbetrag b) {
        return new Geldbetrag(cent - b.cent);
    }

    /** Gleich bis auf einen Cent (Rundung in der Abrechnung). */
    public boolean ungefaehrGleich(Geldbetrag b) {
        return Math.abs(cent - b.cent) <= 1;
    }

    public String anzeige() {
        var f = NumberFormat.getNumberInstance(Locale.GERMANY);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(alsDezimal()) + " €";
    }

    @Override
    public int compareTo(Geldbetrag o) {
        return Long.compare(cent, o.cent);
    }

    static BigDecimal dezimal(String zahl) {
        String t = zahl.strip();
        if (t.contains(",")) t = t.replace(".", "").replace(',', '.');
        return new BigDecimal(t);
    }
}
