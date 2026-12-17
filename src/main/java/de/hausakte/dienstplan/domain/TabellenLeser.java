package de.hausakte.dienstplan.domain;

import de.hausakte.processing.Bereich;
import de.hausakte.processing.Wort;

import java.time.LocalTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest die Tabelle einer „Dienstplanauskunft“ aus OCR-Wörtern mit Positionen. Jede Tabellenzeile beginnt mit einem
 * Datum; Folgezeilen ohne Datum gehören zur Zeile darüber (zweiter Teil des Dienstnamens oder Bemerkung).
 */
public final class TabellenLeser {

    /** Unter dieser OCR-Konfidenz gilt ein Wert als unsicher und wird nachgelesen. */
    static final double MIN_KONFIDENZ = 70;
    private static final Pattern STUNDEN_AM_ANFANG = Pattern.compile("^\\s*(\\d{1,2}\\s*[:.,]?\\s*\\d{2})(?=\\s|$)");
    private static final Pattern GANZTAGS_WORT = Pattern.compile("(?i)urlaub|freiwunsch|krank|frei\\b|feiertag|schule|seminar");
    private static final Pattern TAETIGKEIT = Pattern.compile("^[A-ZÄÖÜ]{2,5}\\d?$");

    /** Eine Textzeile der Seite. */
    private record Textzeile(List<Wort> woerter) {
        int oben() { return woerter.stream().mapToInt(Wort::oben).min().orElse(0); }
        int unten() { return woerter.stream().mapToInt(w -> w.oben() + w.hoehe()).max().orElse(0); }
        String text() { return String.join(" ", woerter.stream().map(Wort::text).toList()); }
    }

    /** Der Rest einer Zeile (nach Datum und Wochentag) mit Zeichenpositionen der Wörter. */
    private record Rest(List<Wort> woerter, String text, int[] anfang) {
        static Rest aus(List<Wort> woerter) {
            var sb = new StringBuilder();
            int[] anfang = new int[woerter.size()];
            for (int i = 0; i < woerter.size(); i++) {
                if (i > 0) sb.append(' ');
                anfang[i] = sb.length();
                sb.append(woerter.get(i).text());
            }
            return new Rest(woerter, sb.toString(), anfang);
        }

        /** Wörter, die den Zeichenbereich [von, bis) berühren. */
        List<Wort> woerterIn(int von, int bis) {
            var treffer = new ArrayList<Wort>();
            for (int i = 0; i < woerter.size(); i++) {
                int ende = anfang[i] + woerter.get(i).text().length();
                if (anfang[i] < bis && ende > von) treffer.add(woerter.get(i));
            }
            return treffer;
        }

        List<Wort> woerterAb(int von) {
            var treffer = new ArrayList<Wort>();
            for (int i = 0; i < woerter.size(); i++) if (anfang[i] >= von) treffer.add(woerter.get(i));
            return treffer;
        }
    }

    private TabellenLeser() {
    }

    /** Unter dieser Konfidenz gilt ein Wort in Beschreibungen als Rauschen (Schattierung, Tabellenlinien). */
    static final double RAUSCHEN = 50;

    /** Was eine Datumszeile aus ihren Nachbarzeilen bekommt. */
    private static final class Zusatz {
        String auftrag;
        String taetigkeit;
        String dienst;
        final List<String> bemerkungen = new ArrayList<>();
    }

    public static Rohtabelle lies(int seite, List<Wort> woerter, Dienstnamen namen) {
        List<Textzeile> zeilen = zeilenBilden(woerter);
        int seitenbreite = woerter.stream().mapToInt(w -> w.links() + w.breite()).max().orElse(1);

        // 1. Datumszeilen finden (bis zur Fußzeile)
        int ende = zeilen.size();
        var datum = new ArrayList<Integer>();
        for (int i = 0; i < zeilen.size(); i++) {
            String t = zeilen.get(i).text();
            if (t.contains("Gesamtzeit") || t.contains("Gesamtzei")) {
                ende = i;
                break;
            }
            if (istDatumszeile(zeilen.get(i).woerter())) datum.add(i);
        }
        var zusaetze = new ArrayList<Zusatz>();
        datum.forEach(i -> zusaetze.add(new Zusatz()));

        // 2. Übrige Zeilen zuordnen: „\ Dienst“ und Bemerkungen nach oben, bekannte Aufträge nach unten
        for (int i = 0; i < ende; i++) {
            if (datum.contains(i)) continue;
            int davor = -1, danach = -1;
            for (int d = 0; d < datum.size(); d++) {
                if (datum.get(d) < i) davor = d;
                else if (danach < 0) danach = d;
            }
            var sauber = new ArrayList<>(sauber(zeilen.get(i).woerter()));
            if (sauber.isEmpty()) continue;
            String text = text(sauber);
            if (text.contains("\\")) {
                if (davor >= 0) zusaetze.get(davor).dienst = text.substring(text.indexOf('\\') + 1).strip();
                continue;
            }
            String taetigkeit = null;
            Wort letztes = sauber.getLast();
            if (sauber.size() >= 2 && TAETIGKEIT.matcher(letztes.text()).matches() && letztes.links() > 0.7 * seitenbreite) {
                taetigkeit = letztes.text();
                sauber.removeLast();
                text = text(sauber);
            }
            if (namen.finde(text).isPresent() && danach >= 0) {
                zusaetze.get(danach).auftrag = text;
                zusaetze.get(danach).taetigkeit = taetigkeit;
            } else if (davor >= 0 && buchstaben(text) >= 3) {
                zusaetze.get(davor).bemerkungen.add(text);
            }
        }

        // 3. Datumszeilen auswerten
        var rohzeilen = new ArrayList<Rohzeile>();
        var datumszeilen = new ArrayList<MonthDay>();
        for (int d = 0; d < datum.size(); d++) {
            List<Wort> w = ohneFuehrendesRauschen(zeilen.get(datum.get(d)).woerter());
            datumszeilen.add(Zeitangaben.tagMonat(w.getFirst().text()).orElse(null));
            zeileAuswerten(seite, d, w, zusaetze.get(d), seitenbreite).ifPresent(rohzeilen::add);
        }
        return new Rohtabelle(rohzeilen, datumszeilen);
    }

    private static boolean istDatumszeile(List<Wort> woerter) {
        List<Wort> w = ohneFuehrendesRauschen(woerter);
        if (w.isEmpty()) return false;
        String erstes = w.getFirst().text();
        if (Zeitangaben.siehtAusWieDatum(erstes)) return true;
        // verlesenes Datum („60312.“), aber gefolgt von einem Wochentag
        long ziffern = erstes.chars().filter(Character::isDigit).count();
        return ziffern >= 3 && w.size() > 1 && Wochentag.aus(w.get(1).text()).isPresent();
    }

    private static List<Wort> ohneFuehrendesRauschen(List<Wort> woerter) {
        int i = 0;
        while (i < woerter.size() && istRauschen(woerter.get(i)) && woerter.get(i).text().chars().noneMatch(Character::isDigit)) i++;
        return woerter.subList(i, woerter.size());
    }

    private static boolean istRauschen(Wort w) {
        String t = w.text();
        if (t.contains("\\")) return false;
        boolean trenner = t.equals("-") || t.equals("–") || t.equals("/");
        return w.konfidenz() < RAUSCHEN || (!trenner && t.chars().noneMatch(Character::isLetterOrDigit))
                || (t.length() == 1 && Character.isLowerCase(t.charAt(0)));
    }

    private static List<Wort> sauber(List<Wort> woerter) {
        return woerter.stream().filter(w -> !istRauschen(w)).toList();
    }

    private static String text(List<Wort> woerter) {
        return String.join(" ", woerter.stream().map(Wort::text).toList()).strip();
    }

    private static Optional<Rohzeile> zeileAuswerten(int seite, int index, List<Wort> woerter, Zusatz zusatz, int seitenbreite) {
        Wort datum = woerter.getFirst();
        int pos = 1;
        Wochentag wochentag = null;
        for (int i = 1; i < Math.min(woerter.size(), 3) && wochentag == null; i++) {
            Optional<Wochentag> w = Wochentag.aus(woerter.get(i).text());
            if (w.isPresent()) {
                wochentag = w.get();
                pos = i + 1;
            }
        }
        Rest rest = Rest.aus(woerter.subList(pos, woerter.size()));
        Set<Feld> unsicher = EnumSet.noneOf(Feld.class);
        if (datum.konfidenz() < MIN_KONFIDENZ || Zeitangaben.tagMonat(datum.text()).isEmpty()) unsicher.add(Feld.DATUM);

        // Uhrzeitspanne und Stunden
        LocalTime beginn = null, ende = null;
        Integer stunden = null;
        Bereich zeitBereich = null, stundenBereich = null;
        int beschreibungAb = 0;
        boolean zeitGefunden = false;
        Matcher m = Zeitangaben.SPANNE.matcher(rest.text());
        if (m.find()) {
            zeitGefunden = true;
            List<Wort> zeitWoerter = rest.woerterIn(m.start(), m.end());
            zeitBereich = Bereich.um(zeitWoerter);
            var spanne = Zeitangaben.spanne(m);
            if (spanne.isPresent()) {
                beginn = spanne.get().von();
                ende = spanne.get().bis();
            }
            if (spanne.isEmpty() || minKonfidenz(zeitWoerter) < MIN_KONFIDENZ) unsicher.add(Feld.ZEIT);
            beschreibungAb = ende(rest, m.end());
            Matcher s = STUNDEN_AM_ANFANG.matcher(rest.text().substring(beschreibungAb));
            if (s.find()) {
                int von = beschreibungAb + s.start(1), bis = beschreibungAb + s.end(1);
                List<Wort> stundenWoerter = rest.woerterIn(von, bis);
                stundenBereich = Bereich.um(stundenWoerter);
                stunden = Zeitangaben.dauerMinuten(s.group(1)).orElse(null);
                if (stunden == null || minKonfidenz(stundenWoerter) < MIN_KONFIDENZ) unsicher.add(Feld.STUNDEN);
                beschreibungAb = ende(rest, bis);
            }
        }

        // Beschreibung (ohne Rauschen), Tätigkeit ganz rechts
        var beschreibung = new ArrayList<>(sauber(rest.woerterAb(beschreibungAb)));
        String taetigkeit = zusatz.taetigkeit;
        if (beschreibung.size() >= 2) {
            Wort letztes = beschreibung.getLast();
            if (TAETIGKEIT.matcher(letztes.text()).matches() && letztes.links() > 0.7 * seitenbreite) {
                taetigkeit = letztes.text();
                beschreibung.removeLast();
            }
        }
        String text = text(beschreibung);
        String bemerkung = zusatz.bemerkungen.isEmpty() ? null : String.join(" ", zusatz.bemerkungen);

        boolean ganztags = (beginn != null && beginn.equals(LocalTime.MIDNIGHT) && ende.equals(LocalTime.MIDNIGHT))
                || (!zeitGefunden && GANZTAGS_WORT.matcher(text).find());
        if (!zeitGefunden && !ganztags && buchstaben(text) < 3 && zusatz.dienst == null) {
            return Optional.empty(); // leerer Tag: nur Datum und Wochentag
        }

        String auftrag, dienst;
        if (text.contains("\\")) {
            auftrag = text.substring(0, text.indexOf('\\')).strip();
            dienst = text.substring(text.indexOf('\\') + 1).strip();
        } else if (zusatz.dienst != null && !ganztags) {
            auftrag = text;
            dienst = zusatz.dienst;
        } else {
            auftrag = null;
            dienst = text;
        }
        if (leerZuNull(auftrag) == null) auftrag = zusatz.auftrag;

        ZeilenArt art = ganztags ? ZeilenArt.GANZTAGS : ZeilenArt.DIENST;
        if (art == ZeilenArt.GANZTAGS) {
            beginn = ende = null;
            stunden = null;
            unsicher.remove(Feld.ZEIT);
            unsicher.remove(Feld.STUNDEN);
            auftrag = null;
            taetigkeit = null;
            if (zusatz.dienst != null) unsicher.add(Feld.DIENST); // „\ Dienst“ unter einem ganztägigen Eintrag passt nicht
        } else {
            if (beginn == null) unsicher.add(Feld.ZEIT);
            if (stunden == null) unsicher.add(Feld.STUNDEN);
        }
        var zellen = new Zellen(seite, Bereich.um(woerter), zeitBereich, stundenBereich);
        return Optional.of(new Rohzeile(index, Zeitangaben.tagMonat(datum.text()).orElse(null), wochentag, art, beginn, ende,
                stunden, leerZuNull(auftrag), leerZuNull(dienst), taetigkeit, bemerkung, unsicher, zellen));
    }

    /**
     * Zeilen so, wie die OCR sie gebildet hat (Block/Absatz/Zeile) – Tesseract folgt dabei auch leicht schiefen Zeilen.
     * Sortiert von oben nach unten, Wörter von links nach rechts.
     */
    private static List<Textzeile> zeilenBilden(List<Wort> woerter) {
        var gruppen = new java.util.LinkedHashMap<String, List<Wort>>();
        for (Wort w : woerter) {
            gruppen.computeIfAbsent(w.block() + "/" + w.absatz() + "/" + w.zeile(), k -> new ArrayList<>()).add(w);
        }
        return gruppen.values().stream()
                .map(z -> { z.sort(Comparator.comparingInt(Wort::links)); return new Textzeile(z); })
                .sorted(Comparator.comparingInt(Textzeile::oben))
                .toList();
    }

    private static int ende(Rest rest, int zeichen) {
        // bis zum Ende des Wortes, in dem das Zeichen liegt
        for (int i = 0; i < rest.woerter().size(); i++) {
            int e = rest.anfang()[i] + rest.woerter().get(i).text().length();
            if (rest.anfang()[i] < zeichen && e >= zeichen) return Math.min(rest.text().length(), e + 1);
        }
        return Math.min(rest.text().length(), zeichen);
    }

    private static double minKonfidenz(List<Wort> woerter) {
        return woerter.stream().mapToDouble(Wort::konfidenz).min().orElse(0);
    }

    private static int buchstaben(String text) {
        return (int) text.chars().filter(Character::isLetter).count();
    }

    private static String leerZuNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
