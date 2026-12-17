package de.hausakte.gehalt.domain;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest eine „Lohn- und Gehaltsabrechnung“ (DATEV-ähnliches Layout) aus dem OCR-Text. */
public final class AbrechnungsLeser {

    private static final Pattern MONAT = Pattern.compile("(?i)abrechnung\\s+(\\d{2})[./](\\d{4})");
    private static final Pattern ARBEITGEBER = Pattern.compile("(?m)^\\W*(.*?\\b(?:GmbH(?: & Co\\.? KG)?|mbH|AG|SE|KG|e\\. ?V\\.))");
    /** Lohnart-Zeile; vor der Nummer darf Störtext stehen, die Nummer selbst kann fehlen (dann muss eine bekannte Bezeichnung folgen). */
    private static final Pattern POSITION = Pattern.compile(
            "(?m)^(?:\\S{1,3}[ \\t]+)?\\W*?(\\d{4})?[ \\t]*(\\p{L}.*?)[ \\t]+(\\d{1,3}[,.:]\\d{2})[.,]*(?:[ \\t]+[-–|])?[ \\t]+"
                    + "(\\d{1,3}[,.]\\d{2}|\\d{5})[.,]?[ \\t]+(?:(\\d{1,3}[,.]\\d{3})[ \\t]+)?(\\S+)");
    /** Pauschale ohne Stunden und Satz, z. B. „3019 Prämie (EBZ) Umlagepfl. 100,00 * * *“. */
    private static final Pattern PAUSCHALE = Pattern.compile(
            "(?m)^(?:\\S{1,3}[ \\t]+)?\\W*?(\\d{4})[ \\t]+(\\p{L}[^\\d\\n]*?)[ \\t]+(-?[\\d.]+,\\d{2})[ \\t]*(?:[*\\s]|$)");
    private static final Pattern OHNE_NUMMER = Pattern.compile("(?i)(zeitlohn|zuschlag|urlaubsentgelt|entgeltfortzahlung|gehalt)\\b.*");
    private static final Pattern ABZUG = Pattern.compile(
            "(?im)^\\W*(Lohnsteuer|Kirchensteuer|Solidaritätszuschlag|KV-Beitrag|RV-Beitrag|AV-Beitrag|PV-Beitrag)[^\\d\\n-]*(-?[\\d.]+,\\d{2})");
    private static final Pattern ZEITRAUM = Pattern.compile("(\\d{2})\\.(\\d{2})\\.\\s*-\\s*\\d{2}\\.\\d{2}\\.(\\d{4})");
    private static final Pattern MONATSNAME = Pattern.compile(
            "(?i)(?:für|abrechnung|monat)\\s+(januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember)\\s+(\\d{4})");
    private static final Pattern MM_JJ = Pattern.compile("(?m)^\\W{0,3}(\\d{2})\\.(\\d{2})/\\d\\b");
    private static final java.util.List<String> MONATE = java.util.List.of("januar", "februar", "märz", "april", "mai", "juni", "juli",
            "august", "september", "oktober", "november", "dezember");
    private static final String BETRAG_MIT_KOMMA = "(-?(?:\\d{1,3}(?:\\.\\d{3})+|\\d+),\\d{2})";
    private static final String BETRAG = "\\s*(-?[\\d.]+[,.]\\d{2})";

    private AbrechnungsLeser() {
    }

    public static Abrechnung lies(String text) {
        YearMonth monat = null;
        Matcher m = MONAT.matcher(text);
        if (m.find()) {
            try {
                monat = YearMonth.of(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            } catch (RuntimeException ungueltig) {
                monat = null;
            }
        }
        if (monat == null) monat = monatAndererFormate(text);
        Matcher ag = ARBEITGEBER.matcher(text);
        String arbeitgeber = ag.find() ? ag.group(1).strip() : null;

        var positionen = new ArrayList<Position>();
        Matcher p = POSITION.matcher(text);
        var zeilen = new java.util.TreeMap<Integer, Position>();
        var ohneSatz = new java.util.ArrayList<Integer>();
        while (p.find()) {
            String text2 = p.group(2).strip();
            if (p.group(1) == null && !OHNE_NUMMER.matcher(text2).matches()) continue;
            Integer zuschlag = p.group(5) == null ? null : Geldbetrag.dezimal(p.group(5).replace('.', ',')).intValue();
            boolean satzLesbar = !p.group(4).matches("\\d{5}");
            if (!satzLesbar) ohneSatz.add(p.start());
            zeilen.put(p.start(), new Position(p.group(1) == null ? "" : p.group(1), text2,
                    Geldbetrag.dezimal(p.group(3).replace('.', ',').replace(':', ',')),
                    satzLesbar ? Geldbetrag.aus(p.group(4)) : Geldbetrag.NULL, zuschlag, zeilenbetrag(p.group(6)), false));
        }
        Matcher pausch = PAUSCHALE.matcher(text);
        while (pausch.find()) {
            if (zeilen.containsKey(pausch.start())) continue;
            Geldbetrag b = betrag(pausch.group(3));
            if (b != null) zeilen.put(pausch.start(), new Position(pausch.group(1), pausch.group(2).strip(), java.math.BigDecimal.ZERO,
                    Geldbetrag.NULL, null, b, false));
        }
        // verlesener Satz in einer Zuschlagszeile: Zuschläge rechnen auf den Grundlohn – den nehmen wir vom Zeitlohn
        Geldbetrag grundsatz = zeilen.values().stream().filter(x -> x.zuschlagProzent() == null && x.text().toLowerCase().startsWith("zeitlohn")
                && !x.satz().equals(Geldbetrag.NULL)).map(Position::satz).findFirst().orElse(null);
        for (int start : ohneSatz) {
            Position x = zeilen.get(start);
            if (grundsatz != null && x.zuschlagProzent() != null) {
                zeilen.put(start, new Position(x.lohnart(), x.text(), x.stunden(), grundsatz, x.zuschlagProzent(), x.betrag(), false));
            } else {
                zeilen.remove(start);
            }
        }
        // Lohnarten nur im bekannten Layout („Lohn- und Gehaltsabrechnung MM.JJJJ“) – andere Formate: nur Eckdaten
        if (MONAT.matcher(text).find()) positionen.addAll(zeilen.values());
        var abzuege = new LinkedHashMap<String, Geldbetrag>();
        Matcher a = ABZUG.matcher(text);
        while (a.find()) {
            Geldbetrag g = betrag(a.group(2));
            if (g != null) abzuege.putIfAbsent(a.group(1), g);
        }
        Geldbetrag summe = wert(text, "Summe gesetzlicher Abzüge");
        Geldbetrag brutto = wert(text, "GESAMTBRUTTO:?");
        if (brutto == null) brutto = ersterWert(text, "Gesamtbrutto EBV", "Gesamtbrutto \\(EBeschV\\)", "Gesamt-Brutto", "Gesamtbrutto");
        Geldbetrag netto = wert(text, "NETTOVERDIENST:?");
        if (netto == null) netto = ersterWert(text, "Netto EBV", "Netto-Verdienst", "Nettoentgelt", "Nettobezüge", "Netto");
        Geldbetrag auszahlung = wert(text, "ZAHLBETRAG:?");
        if (auszahlung == null) auszahlung = ersterWert(text, "Auszahlungs-?betrag", "Auszahlung");
        return new Abrechnung(monat, arbeitgeber, positionen, brutto, abzuege,
                summe == null ? null : Geldbetrag.cent(Math.abs(summe.cent())), netto, auszahlung, List.of());
    }

    private static Geldbetrag wert(String text, String beschriftung) {
        Matcher m = Pattern.compile("(?i)" + beschriftung + "[^\\d\\n-]*" + BETRAG).matcher(text);
        return m.find() ? betrag(m.group(1)) : null;
    }

    private static Geldbetrag betrag(String text) {
        try {
            return Geldbetrag.aus(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Betrag am Zeilenende: Störzeichen weg; ganz ohne Komma (OCR hat es verschluckt) sind die letzten zwei Ziffern Cent. */
    static Geldbetrag zeilenbetrag(String roh) {
        String t = roh.replaceAll("[^\\d,.-]", "").replaceAll("[.,]+$", "");
        if (t.matches("\\d{3,}")) return Geldbetrag.cent(Long.parseLong(t));
        return t.isEmpty() ? null : betrag(t);
    }

    private static YearMonth monatAndererFormate(String text) {
        try {
            Matcher z = ZEITRAUM.matcher(text);
            if (z.find()) return YearMonth.of(Integer.parseInt(z.group(3)), Integer.parseInt(z.group(2)));
            Matcher n = MONATSNAME.matcher(text);
            if (n.find()) return YearMonth.of(Integer.parseInt(n.group(2)), MONATE.indexOf(n.group(1).toLowerCase(java.util.Locale.GERMAN)) + 1);
            Matcher k = MM_JJ.matcher(text);
            if (k.find()) return YearMonth.of(2000 + Integer.parseInt(k.group(2)), Integer.parseInt(k.group(1)));
        } catch (java.time.DateTimeException ungueltig) {
            return null;
        }
        return null;
    }

    /** Erster Betrag mit Komma in derselben Zeile hinter einer der Beschriftungen (in dieser Reihenfolge versucht). */
    private static Geldbetrag ersterWert(String text, String... beschriftungen) {
        for (String b : beschriftungen) {
            Matcher m = Pattern.compile("(?im)" + b + "\\b[^\\n]*?" + BETRAG_MIT_KOMMA).matcher(text);
            while (m.find()) {
                Geldbetrag g = betrag(m.group(1));
                if (g != null) return Geldbetrag.cent(Math.abs(g.cent()));
            }
        }
        return null;
    }
}
