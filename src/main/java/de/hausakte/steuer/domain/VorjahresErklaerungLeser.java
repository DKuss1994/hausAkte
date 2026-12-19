package de.hausakte.steuer.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest aus dem Ausdruck einer abgegebenen Einkommensteuererklärung („Hauptvordruck ESt 1 A“, Druck über ERiC-Print,
 * z. B. aus Mein ELSTER oder Taxfix) die Angaben, die sich meist jedes Jahr wiederholen: Entfernung, Homeoffice-Tage,
 * Arbeitsmittel und weitere Werbungskosten je Person, Spenden, Kinderbetreuung, haushaltsnahe Aufwendungen.
 */
public final class VorjahresErklaerungLeser {

    /** Ein Einzelposten wie „Telefonkosten … 120“. */
    public record Posten(String bezeichnung, long cent) {
    }

    public record Person(String vorname, Integer km, Integer tage, Integer homeofficeTage, long arbeitsmittel, long weitereWerbungskosten,
                         long gewerkschaft, long lohnersatz, List<Posten> posten) {
        public long werbungskosten() {
            return arbeitsmittel + weitereWerbungskosten;
        }
    }

    public record Erklaerung(int jahr, List<Person> personen, long spenden, long parteispenden, long kinderbetreuung,
                             long haushaltsnah, long handwerker) {
        public Optional<Person> person(String vorname) {
            return personen.stream().filter(p -> p.vorname() != null && p.vorname().equalsIgnoreCase(vorname)).findFirst();
        }
    }

    private static final Pattern JAHR = Pattern.compile("(?m)^\\s*(20\\d\\d)\\s+Seite\\s+\\d+\\s+von\\s+\\d+");
    private static final Pattern ZEILE = Pattern.compile("^\\s*(\\d{1,3})\\s+(.*?)\\s*$");
    private static final Pattern WERT_AM_ENDE = Pattern.compile("\\s{3,}(-?\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?)\\s*$");
    private static final Pattern NUR_WERT = Pattern.compile("^\\s*(?:\\S{1,3}\\s+)?(-?\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?)\\s*$");

    private VorjahresErklaerungLeser() {
    }

    public static boolean istErklaerung(String text) {
        return text != null && text.contains("Hauptvordruck ESt 1") && JAHR.matcher(text).find();
    }

    public static Optional<Erklaerung> lies(String text) {
        if (!istErklaerung(text)) return Optional.empty();
        Matcher j = JAHR.matcher(text);
        j.find();
        int jahr = Integer.parseInt(j.group(1));
        String[] z = text.split("\\R");

        var vornamen = new ArrayList<String>();
        var personen = new ArrayList<Person>();
        var lohnersatz = new ArrayList<Long>();
        long spenden = 0, parteien = 0, betreuung = 0, haushaltsnah = 0, handwerker = 0;

        String abschnitt = "";
        // Werte der aktuellen Anlage N
        Integer km = null, tage = null, homeoffice = null;
        long arbeitsmittel = 0, weitere = 0, gewerkschaft = 0;
        var posten = new ArrayList<Posten>();
        String offeneBezeichnung = null;

        for (int i = 0; i < z.length; i++) {
            String zeile = z[i];
            String t = zeile.strip();
            if (t.startsWith("Anlage ") || t.startsWith("Hauptvordruck")) {
                if (abschnitt.startsWith("N")) {
                    personen.add(new Person(null, km, tage, homeoffice, arbeitsmittel, weitere, gewerkschaft, 0, List.copyOf(posten)));
                }
                abschnitt = t.startsWith("Anlage N (") ? "N" : t.startsWith("Anlage Sonderausgaben") ? "SA" : t.startsWith("Anlage Kind") ? "KIND"
                        : t.startsWith("Anlage Haushaltsnahe") ? "HH" : t.startsWith("Hauptvordruck") ? "HV" : "ANDERE";
                km = tage = homeoffice = null;
                arbeitsmittel = weitere = gewerkschaft = 0;
                posten.clear();
                offeneBezeichnung = null;
                continue;
            }
            String klein = t.toLowerCase(Locale.ROOT);
            if (abschnitt.equals("HV")) {
                if (t.matches("\\d{1,2}\\s+Vorname") || t.matches("\\d{1,2}\\s+Vorname\\s*")) {
                    String n = naechsteZeile(z, i);
                    if (n != null) vornamen.add(n.strip());
                }
                if (klein.contains("einkommensersatzleistungen, die dem")) {
                    Long w = wert(z, i);
                    if (w != null) lohnersatz.add(w);
                }
                continue;
            }
            Matcher m = ZEILE.matcher(zeile);
            if (!m.matches()) continue;
            int nr = Integer.parseInt(m.group(1));
            String rest = m.group(2).toLowerCase(Locale.ROOT);
            switch (abschnitt) {
                case "N" -> {
                    if (nr == 29 && rest.startsWith("aufgesucht")) tage = ganz(wert(z, i));
                    else if (nr == 30 && rest.startsWith("einfache entfernung")) km = km == null ? ganz(wert(z, i)) : km;
                    else if (nr == 58 && rest.contains("arbeitsplatz")) homeoffice = ganz(wert(z, i));
                    else if (nr == 56 && rest.startsWith("summe")) arbeitsmittel = nullOder(wert(z, i));
                    else if (nr == 64 && rest.contains("summe")) weitere = nullOder(wert(z, i));
                    else if (rest.contains("berufsverbänden") || rest.contains("gewerkschaft")) gewerkschaft += nullOder(wert(z, i));
                    else if ((nr == 54 || nr == 62) && (rest.startsWith("art der arbeitsmittel") || rest.startsWith("bezeichnung"))) {
                        offeneBezeichnung = bezeichnung(z, i);
                    } else if ((nr == 54 || nr == 62) && rest.startsWith("betrag")) {
                        Long w = wert(z, i);
                        if (w != null) posten.add(new Posten(offeneBezeichnung == null ? "Werbungskosten" : offeneBezeichnung, w));
                        offeneBezeichnung = null;
                    }
                }
                case "SA" -> {
                    if (rest.contains("an politische parteien") && !rest.startsWith("beschreibung")) parteien = Math.max(parteien, nullOder(wert(z, i)));
                    else if (rest.contains("steuerbegünstigte zwecke") && !rest.startsWith("beschreibung")) spenden = Math.max(spenden, nullOder(wert(z, i)));
                }
                case "KIND" -> {
                    if (rest.contains("kinderbetreuung") && !rest.contains("erstattet")) betreuung += nullOder(wert(z, i));
                }
                case "HH" -> {
                    if (rest.contains("handwerker")) handwerker += nullOder(wert(z, i));
                    else if (rest.contains("haushaltsnah") || rest.contains("dienstleistung")) haushaltsnah += nullOder(wert(z, i));
                }
                default -> {
                }
            }
        }
        if (abschnitt.startsWith("N")) {
            personen.add(new Person(null, km, tage, homeoffice, arbeitsmittel, weitere, gewerkschaft, 0, List.copyOf(posten)));
        }
        // Anlagen N stehen in der Reihenfolge Person A, Person B – wie die Vornamen im Hauptvordruck
        var mitNamen = new ArrayList<Person>();
        for (int i = 0; i < personen.size(); i++) {
            Person p = personen.get(i);
            mitNamen.add(new Person(i < vornamen.size() ? vornamen.get(i) : null, p.km(), p.tage(), p.homeofficeTage(), p.arbeitsmittel(),
                    p.weitereWerbungskosten(), p.gewerkschaft(), i < lohnersatz.size() ? lohnersatz.get(i) : 0, p.posten()));
        }
        return Optional.of(new Erklaerung(jahr, mitNamen, spenden, parteien, betreuung, haushaltsnah, handwerker));
    }

    /** Wert am Zeilenende oder in den nächsten Zeilen (der Ausdruck bricht lange Beschriftungen um). */
    static Long wert(String[] z, int i) {
        Matcher m = WERT_AM_ENDE.matcher(z[i]);
        if (m.find()) return cent(m.group(1));
        for (int j = i + 1; j < Math.min(z.length, i + 4); j++) {
            if (z[j].isBlank()) continue;
            if (ZEILE.matcher(z[j]).matches() && !NUR_WERT.matcher(z[j]).matches()) return null;
            Matcher n = NUR_WERT.matcher(z[j]);
            if (n.matches()) return cent(n.group(1));
            Matcher e = WERT_AM_ENDE.matcher(z[j]);
            if (e.find()) return cent(e.group(1));
        }
        return null;
    }

    private static String bezeichnung(String[] z, int i) {
        String[] teile = z[i].strip().split("\\s{3,}");
        var sb = new StringBuilder(teile.length > 2 ? teile[teile.length - 1] : "");
        for (int j = i + 1; j < Math.min(z.length, i + 4); j++) {
            String t = z[j].strip();
            if (t.isEmpty() || ZEILE.matcher(z[j]).matches()) break;
            sb.append(' ').append(t);
        }
        return sb.toString().replaceAll("\\s+", " ").strip();
    }

    private static String naechsteZeile(String[] z, int i) {
        for (int j = i + 1; j < Math.min(z.length, i + 4); j++) if (!z[j].isBlank()) return z[j];
        return null;
    }

    static long cent(String zahl) {
        String t = zahl.replace(".", "");
        if (t.contains(",")) return Math.round(Double.parseDouble(t.replace(",", ".")) * 100);
        return Long.parseLong(t) * 100;
    }

    private static long nullOder(Long w) {
        return w == null ? 0 : w;
    }

    private static Integer ganz(Long cent) {
        return cent == null ? null : (int) (cent / 100);
    }
}
