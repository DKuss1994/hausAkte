package de.hausakte.steuer.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ein steuerlich relevanter Betrag aus einem Beleg (z. B. Kita-Gebühren, Arbeitskosten einer Handwerkerrechnung).
 * Welche Kategorien ein Beleg haben kann, entscheiden Regeln über Dokumentart und Stichwörter; den Betrag liest das
 * Sprachmodell oder – ohne Sprachmodell – eine einfache Betragssuche.
 */
public final class Steuerposten {

    public enum Kategorie {
        KINDERBETREUUNG("Kinderbetreuung", false),
        HAUSHALTSNAH("Haushaltsnahe Dienstleistungen", false),
        HANDWERKER("Handwerker (Arbeitskosten)", false),
        KRANKHEIT("Krankheitskosten", false),
        SPENDE("Spenden", false),
        LOHNERSATZ("Elterngeld / Krankengeld", true),
        GEWERKSCHAFT("Gewerkschaft", true),
        EUER_EINNAHME("Selbstständigkeit: Einnahme", true),
        EUER_AUSGABE("Selbstständigkeit: Ausgabe", true);

        public final String name;
        /** Gehört zu einer Person (sonst zum Haushalt). */
        public final boolean jePerson;

        Kategorie(String name, boolean jePerson) {
            this.name = name;
            this.jePerson = jePerson;
        }
    }

    private Steuerposten() {
    }

    private static final Pattern SPENDE = Pattern.compile("zuwendungsbest[äa]tigung|spendenbescheinigung|spendenquittung|bestätigung über (geld)?zuwendungen");
    private static final Pattern GEWERKSCHAFT = Pattern.compile("gewerkschaft|ver\\.di|ig metall|ig bce|ig bau|\\bngg\\b|\\bevg\\b|\\bgew\\b|\\bgdp\\b");
    private static final Pattern BEITRAG = Pattern.compile("beitrag|beiträge|mitglied");
    private static final Pattern NEBENKOSTEN = Pattern.compile("nebenkosten|betriebskosten|heizkostenabrechnung|hausgeld");
    private static final Pattern HANDWERK = Pattern.compile("arbeitslohn|lohnkosten|arbeitszeit|monteur|montage|arbeitsleistung|anfahrt|reparatur|wartung|"
            + "schornsteinfeger|malerarbeiten|installation|handwerk");
    private static final Pattern HAUSHALTSHILFE = Pattern.compile("reinigung|gartenpflege|haushaltshilfe|winterdienst|treppenhaus|hausmeister|pflegedienst");
    private static final Pattern KITA = Pattern.compile("kita|kindertages|tagesmutter|tagespflege|elternbeitr|kindergarten|ogs|betreuungsbeitr|hort");
    private static final Pattern KRANKHEIT = Pattern.compile("rechnung|zuzahlung|quittung|eigenanteil|liquidation|privatrezept|heil- und kostenplan|kassenbon");

    /** Kategorien, die ein Beleg dieser Art mit diesem Text haben kann (leer: steuerlich nicht relevant). */
    public static List<Kategorie> kategorien(String art, String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        String a = art == null ? "" : art;
        var k = new ArrayList<Kategorie>();
        if (SPENDE.matcher(t).find()) k.add(Kategorie.SPENDE);
        // Elterngeld/Krankengeld werden bewusst NICHT gesammelt: Bescheide wiederholen dieselben Zahlungstabellen (Messung 12/2026:
        // unbrauchbare Summen), und das Finanzamt kennt die Beträge ohnehin (vorausgefüllte Steuererklärung). → Eingabefeld.
        if (GEWERKSCHAFT.matcher(t).find() && BEITRAG.matcher(t).find()) k.add(Kategorie.GEWERKSCHAFT);
        switch (a) {
            case "kita-schule" -> {
                if (KITA.matcher(t).find()) k.add(Kategorie.KINDERBETREUUNG);
            }
            case "wohnen" -> {
                if (NEBENKOSTEN.matcher(t).find()) {
                    k.add(Kategorie.HAUSHALTSNAH);
                    k.add(Kategorie.HANDWERKER);
                } else if (HANDWERK.matcher(t).find()) {
                    k.add(Kategorie.HANDWERKER);
                }
            }
            case "rechnung" -> {
                if (HAUSHALTSHILFE.matcher(t).find()) k.add(Kategorie.HAUSHALTSNAH);
                if (HANDWERK.matcher(t).find()) k.add(Kategorie.HANDWERKER);
                if (KITA.matcher(t).find() && !k.contains(Kategorie.KINDERBETREUUNG)) k.add(Kategorie.KINDERBETREUUNG);
            }
            case "gesundheit" -> {
                if (KRANKHEIT.matcher(t).find()) k.add(Kategorie.KRANKHEIT);
            }
            // „selbststaendigkeit“: wird in der Buchhaltung (EÜR-Journal) gebucht, nicht hier gesammelt
            default -> {
            }
        }
        return List.copyOf(k);
    }

    private static final Pattern GESAMT = Pattern.compile("(?i)(gesamtbetrag|rechnungsbetrag|endbetrag|zu zahlen|zahlbetrag|gesamt|summe|betrag)[^\\n\\d-]{0,40}"
            + "(\\d{1,3}(?:\\.\\d{3})*,\\d{2})");

    /** Einfache Betragssuche ohne Sprachmodell: letzter „Gesamtbetrag … 123,45“ im Text. */
    public static Long gesamtbetrag(String text) {
        if (text == null) return null;
        Matcher m = GESAMT.matcher(text);
        Long letzter = null;
        while (m.find()) letzter = Math.round(Double.parseDouble(m.group(2).replace(".", "").replace(",", ".")) * 100);
        return letzter;
    }
}
