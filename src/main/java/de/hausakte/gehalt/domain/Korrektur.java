package de.hausakte.gehalt.domain;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Von Hand berichtigte Werte einer Abrechnung (vom Papier abgelesen). {@code null} bzw. fehlender Eintrag = unverändert.
 * Positionen werden über ihre Nummer (0, 1, …) in der gelesenen Reihenfolge angesprochen.
 */
public record Korrektur(YearMonth monat, Map<Integer, BigDecimal> stunden, Map<Integer, Geldbetrag> betraege, Geldbetrag brutto,
                        Geldbetrag summeAbzuege, Geldbetrag netto, Geldbetrag auszahlung) {

    private static final Pattern MONAT = Pattern.compile("(\\d{1,2})\\.(\\d{4})");
    private static final Pattern ZEILE = Pattern.compile("(stunden|betrag)\\.(\\d{1,3})");
    private static final Pattern STUNDEN = Pattern.compile("\\d{1,3}([.,]\\d{1,2})?");

    public Korrektur {
        stunden = stunden == null ? Map.of() : Map.copyOf(stunden);
        betraege = betraege == null ? Map.of() : Map.copyOf(betraege);
    }

    public boolean istLeer() {
        return monat == null && stunden.isEmpty() && betraege.isEmpty() && brutto == null && summeAbzuege == null && netto == null
                && auszahlung == null;
    }

    /** Aus Formularfeldern: monat, brutto, abzuege, netto, auszahlung, stunden.N, betrag.N – leere Felder zählen nicht. */
    public static Korrektur ausFormular(Map<String, String> felder) {
        YearMonth monat = null;
        Geldbetrag brutto = null, abzuege = null, netto = null, auszahlung = null;
        var stunden = new TreeMap<Integer, BigDecimal>();
        var betraege = new TreeMap<Integer, Geldbetrag>();
        for (var e : felder.entrySet()) {
            String wert = e.getValue() == null ? "" : e.getValue().strip();
            if (wert.isEmpty()) continue;
            switch (e.getKey()) {
                case "monat" -> monat = monat(wert);
                case "brutto" -> brutto = geld(wert);
                case "abzuege" -> abzuege = geld(wert);
                case "netto" -> netto = geld(wert);
                case "auszahlung" -> auszahlung = geld(wert);
                default -> {
                    Matcher m = ZEILE.matcher(e.getKey());
                    if (!m.matches()) continue;
                    int nr = Integer.parseInt(m.group(2));
                    if (m.group(1).equals("betrag")) betraege.put(nr, geld(wert));
                    else stunden.put(nr, stunden(wert));
                }
            }
        }
        return new Korrektur(monat, stunden, betraege, brutto, abzuege, netto, auszahlung);
    }

    private static YearMonth monat(String s) {
        Matcher m = MONAT.matcher(s);
        try {
            if (m.matches()) return YearMonth.of(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (DateTimeException ignoriert) {
            // fällt unten durch
        }
        throw new IllegalArgumentException("„" + s + "“ ist kein Monat – bitte wie 02.2026 schreiben.");
    }

    private static Geldbetrag geld(String s) {
        try {
            return Geldbetrag.aus(s);
        } catch (IllegalArgumentException | ArithmeticException e) {
            throw new IllegalArgumentException("„" + s + "“ ist kein Betrag – bitte wie 1.234,56 schreiben.");
        }
    }

    private static BigDecimal stunden(String s) {
        if (!STUNDEN.matcher(s).matches()) throw new IllegalArgumentException("„" + s + "“ sind keine Stunden – bitte wie 46,50 schreiben.");
        return new BigDecimal(s.replace(',', '.'));
    }
}
