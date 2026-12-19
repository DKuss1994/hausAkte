package de.hausakte.steuer.application;

import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.steuer.domain.Angaben;
import de.hausakte.steuer.domain.Berechnung;
import de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser;
import de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser.Feld;
import de.hausakte.steuer.domain.Steuerregeln;
import de.hausakte.steuer.domain.Steuerposten;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Stellt die Angaben für ein Steuerjahr zusammen: Vorschläge aus den Belegen (Lohnsteuerbescheinigung, Dienstplan),
 * überschrieben von dem, was von Hand eingetragen wurde – und rechnet Zusammen- gegen Einzelveranlagung.
 */
public class SteuerAusfuellhilfe {

    /** Ein Eingabefeld der Seite. */
    public enum Feldart { GELD, ZAHL }

    public record Feldwert(String schluessel, String bezeichnung, Feldart art, Long vorschlag, String quelle,
                           UUID quelleDokument, Long vonHand) {
        public Long wert() {
            return vonHand != null ? vonHand : vorschlag;
        }

        public long wertOderNull() {
            Long w = wert();
            return w == null ? 0 : w;
        }
    }

    public record Partnerangaben(PersonAnsicht person, List<Feldwert> felder, boolean lohnsteuerbescheinigungDa,
                                 String dienstplanHinweis) {
        Feldwert feld(String schluessel) {
            return felder.stream().filter(f -> f.schluessel().endsWith("." + schluessel)).findFirst().orElseThrow();
        }
    }

    public record Uebersicht(int jahr, List<PersonAnsicht> kandidaten, List<Partnerangaben> partner, List<Feldwert> haushalt,
                             Berechnung.Vergleich vergleich, List<PostenAnsicht> posten) {
        public long offen() {
            return posten.stream().filter(p -> p.posten().status().equals(SteuerbelegeSammeln.Posten.VORSCHLAG)).count();
        }
    }

    /** Ein gesammelter Posten mit Titel und Kurzfassung des Belegs. */
    public record PostenAnsicht(SteuerbelegeSammeln.Posten posten, String titel, String kurz, boolean doppelt) {
        public PostenAnsicht(SteuerbelegeSammeln.Posten posten, String titel, String kurz) {
            this(posten, titel, kurz, false);
        }

        /**
         * Zählt in der Schätzung mit: nicht verworfen, nicht doppelt; Lohnersatz (Elterngeld …) erst nach Bestätigung –
         * Bescheide wiederholen dieselbe Zahlungstabelle, und das Finanzamt kennt die Beträge ohnehin (vorausgefüllt).
         */
        public boolean zaehlt() {
            if (doppelt || posten.status().equals(SteuerbelegeSammeln.Posten.VERWORFEN)) return false;
            return posten.kategorie() != Steuerposten.Kategorie.LOHNERSATZ || posten.status().equals(SteuerbelegeSammeln.Posten.BESTAETIGT);
        }

        public String hinweis() {
            if (doppelt) return "steht schon in einem anderen Beleg";
            if (posten.kategorie() == Steuerposten.Kategorie.LOHNERSATZ && !posten.status().equals(SteuerbelegeSammeln.Posten.BESTAETIGT)) {
                return "zählt erst nach „Passt“ – steht meist schon in den vorausgefüllten Daten";
            }
            return null;
        }
    }

    /** Gleicher Betrag, gleiche Kategorie, gleiches Jahr, gleiche Person aus mehreren Belegen: nur der erste zählt. */
    static List<PostenAnsicht> doppelteMarkieren(List<PostenAnsicht> liste) {
        var gesehen = new java.util.HashSet<String>();
        var ergebnis = new ArrayList<PostenAnsicht>();
        // bestätigte zuerst, damit sie nicht als Doppel gelten
        var sortiert = new ArrayList<>(liste);
        sortiert.sort(java.util.Comparator.comparing(x -> !x.posten().status().equals(SteuerbelegeSammeln.Posten.BESTAETIGT)));
        var doppelt = new java.util.HashSet<UUID>();
        for (var x : sortiert) {
            if (x.posten().status().equals(SteuerbelegeSammeln.Posten.VERWORFEN)) continue;
            String schluessel = x.posten().kategorie() + "|" + x.posten().jahr() + "|" + x.posten().cent() + "|" + x.posten().person();
            if (!gesehen.add(schluessel)) doppelt.add(x.posten().id());
        }
        for (var x : liste) ergebnis.add(new PostenAnsicht(x.posten(), x.titel(), x.kurz(), doppelt.contains(x.posten().id())));
        return ergebnis;
    }

    /** Port: gesammelte Posten eines Jahres. */
    public interface Postenquelle {
        List<PostenAnsicht> posten(int jahr);

        void aendern(UUID posten, String status, Long cent);
    }

    /** Port: Belege im Archiv. */
    public interface Belege {
        record Bescheinigung(UUID dokument, Optional<PersonId> person, String text) {
        }

        record Arbeitstage(int tage, List<Integer> monate) {
        }

        List<Bescheinigung> lohnsteuerbescheinigungen();

        Map<PersonId, Arbeitstage> arbeitstage(int jahr);

        /** Personen mit Gehalts- oder Lohnsteuerunterlagen – Vorschlag für die Steuerpflichtigen. */
        List<PersonId> mitArbeitsunterlagen();
    }

    /** Port: von Hand eingetragene Werte je Jahr (Schlüssel → Cent bzw. Zahl als Text; „partner1/2“ → Personen-ID oder „keine“). */
    public interface Speicher {
        Map<String, String> laden(int jahr);

        void speichern(int jahr, Map<String, String> werte);
    }

    static final Map<String, String> PERSONENFELDER = new LinkedHashMap<>();
    static final Map<String, String> HAUSHALTSFELDER = new LinkedHashMap<>();

    static {
        PERSONENFELDER.put("brutto", "Bruttoarbeitslohn (Zeile 3)");
        PERSONENFELDER.put("lohnsteuer", "Einbehaltene Lohnsteuer (Zeile 4)");
        PERSONENFELDER.put("soli", "Einbehaltener Solidaritätszuschlag (Zeile 5)");
        PERSONENFELDER.put("rvAn", "Rentenversicherung Arbeitnehmeranteil (Zeile 23a)");
        PERSONENFELDER.put("rvAg", "Rentenversicherung Arbeitgeberanteil (Zeile 22a)");
        PERSONENFELDER.put("kv", "Krankenversicherung (Zeile 25)");
        PERSONENFELDER.put("pv", "Pflegeversicherung (Zeile 26)");
        PERSONENFELDER.put("av", "Arbeitslosenversicherung (Zeile 27)");
        PERSONENFELDER.put("lohnersatz", "Elterngeld, Krankengeld u. ä. (steht in den vorausgefüllten Daten von Mein ELSTER)");
        PERSONENFELDER.put("gewinn", "Gewinn aus Selbstständigkeit (EÜR)");
        PERSONENFELDER.put("km", "Entfernung zur Arbeit (km, einfach)");
        PERSONENFELDER.put("fahrtTage", "Arbeitstage mit Fahrt");
        PERSONENFELDER.put("homeofficeTage", "Homeoffice-Tage");
        PERSONENFELDER.put("gewerkschaft", "Gewerkschaftsbeiträge");
        PERSONENFELDER.put("weitereWk", "Weitere Werbungskosten (Arbeitsmittel, Fortbildung …)");
        HAUSHALTSFELDER.put("kinder", "Kinder");
        HAUSHALTSFELDER.put("kindergeldMonate", "Monate Kindergeld (alle Kinder zusammen)");
        HAUSHALTSFELDER.put("kinderbetreuung", "Kinderbetreuungskosten (Kita, ohne Essen)");
        HAUSHALTSFELDER.put("haushaltsnah", "Haushaltsnahe Dienstleistungen (z. B. aus Nebenkosten)");
        HAUSHALTSFELDER.put("handwerker", "Handwerker – nur Arbeitskosten");
        HAUSHALTSFELDER.put("krankheit", "Krankheitskosten (Arzt, Zahnarzt, Brille, Apotheke – selbst bezahlt)");
        HAUSHALTSFELDER.put("spenden", "Spenden und Mitgliedsbeiträge (gemeinnützig)");
    }

    static final java.util.Set<String> ZAHLEN = java.util.Set.of("km", "fahrtTage", "homeofficeTage", "kinder", "kindergeldMonate");

    private final Belege belege;
    private final Speicher speicher;
    private final Personen personen;
    private final Postenquelle postenquelle;
    private final java.util.function.IntFunction<Map<PersonId, Long>> gewinne;

    public SteuerAusfuellhilfe(Belege belege, Speicher speicher, Personen personen, Postenquelle postenquelle,
                               java.util.function.IntFunction<Map<PersonId, Long>> gewinne) {
        this.belege = belege;
        this.speicher = speicher;
        this.personen = personen;
        this.postenquelle = postenquelle;
        this.gewinne = gewinne;
    }

    /** Posten bestätigen („passt“), verwerfen („weg“) oder mit anderem Betrag bestätigen. */
    public void postenAendern(UUID posten, String aktion, String betrag) {
        switch (aktion) {
            case "passt" -> postenquelle.aendern(posten, SteuerbelegeSammeln.Posten.BESTAETIGT, betrag == null || betrag.isBlank() ? null : cent(betrag));
            case "weg" -> postenquelle.aendern(posten, SteuerbelegeSammeln.Posten.VERWORFEN, null);
            default -> throw new IllegalArgumentException("Unbekannte Aktion " + aktion);
        }
    }

    public static boolean unterstuetzt(int jahr) {
        return Steuerregeln.fuer(jahr).isPresent();
    }

    public Uebersicht uebersicht(int jahr) {
        Steuerregeln regeln = Steuerregeln.fuer(jahr).orElseThrow(() -> new IllegalArgumentException("Für " + jahr + " gibt es noch keine Steuerregeln."));
        Map<String, String> hand = speicher.laden(jahr);
        List<PersonAnsicht> menschen = personen.alle().stream().filter(p -> !p.haushalt()).toList();
        List<PersonAnsicht> partner = partner(hand, menschen);

        var bescheinigungen = new HashMap<PersonId, List<Belege.Bescheinigung>>();
        for (var b : belege.lohnsteuerbescheinigungen()) {
            var gelesen = LohnsteuerbescheinigungLeser.lies(b.text());
            if (b.person().isPresent() && gelesen.jahr().filter(j -> j == jahr).isPresent()) {
                bescheinigungen.computeIfAbsent(b.person().get(), k -> new ArrayList<>()).add(b);
            }
        }
        var tage = belege.arbeitstage(jahr);
        var gesammelt = doppelteMarkieren(postenquelle.posten(jahr));
        var gezaehlt = gesammelt.stream().filter(PostenAnsicht::zaehlt).map(PostenAnsicht::posten).toList();
        var journal = gewinne.apply(jahr);

        var liste = new ArrayList<Partnerangaben>();
        for (PersonAnsicht p : partner) {
            var vorschlag = new HashMap<String, Long>();
            var quelle = new HashMap<String, String>();
            UUID beleg = null;
            for (var b : bescheinigungen.getOrDefault(p.id(), List.of())) { // mehrere Arbeitgeber: Summe
                var w = LohnsteuerbescheinigungLeser.lies(b.text());
                beleg = b.dokument();
                Map<String, Feld> zuordnung = Map.of("brutto", Feld.BRUTTO, "lohnsteuer", Feld.LOHNSTEUER, "soli", Feld.SOLI,
                        "rvAn", Feld.RV_ARBEITNEHMER, "rvAg", Feld.RV_ARBEITGEBER, "kv", Feld.KV, "pv", Feld.PV, "av", Feld.AV,
                        "lohnersatz", Feld.LOHNERSATZ);
                zuordnung.forEach((k, f) -> {
                    if (w.werte().containsKey(f)) {
                        vorschlag.merge(k, w.wert(f), Long::sum);
                        quelle.put(k, "Lohnsteuerbescheinigung");
                    }
                });
            }
            // gesammelte Posten dieser Person (ohne Person: erste/r Steuerpflichtige/r)
            boolean erster = partner.getFirst().equals(p);
            var eigene = gezaehlt.stream().filter(x -> x.kategorie().jePerson
                    && (p.id().equals(x.person()) || x.person() == null && erster
                        || x.person() != null && erster && partner.stream().noneMatch(q -> q.id().equals(x.person())))).toList();
            for (var x : eigene) {
                String feld = switch (x.kategorie()) {
                    case LOHNERSATZ -> "lohnersatz";
                    case GEWERKSCHAFT -> "gewerkschaft";
                    case EUER_EINNAHME, EUER_AUSGABE -> "gewinn";
                    default -> null;
                };
                if (feld == null) continue;
                long betrag = x.kategorie() == Steuerposten.Kategorie.EUER_AUSGABE ? -x.cent() : x.cent();
                vorschlag.merge(feld, betrag, Long::sum);
                quelle.merge(feld, "Belegen", (alt, neu) -> alt.contains("Lohnsteuer") ? "Lohnsteuerbescheinigung und Belegen" : alt);
            }
            if (journal.containsKey(p.id())) {
                vorschlag.put("gewinn", journal.get(p.id()));
                quelle.put("gewinn", "Buchhaltung (EÜR-Journal)");
            }
            String dienstplanHinweis = null;
            Belege.Arbeitstage a = tage.get(p.id());
            if (a != null && a.tage() > 0) {
                vorschlag.put("fahrtTage", (long) a.tage());
                quelle.put("fahrtTage", "Dienstplan");
                if (a.monate().size() < 12) {
                    dienstplanHinweis = "Dienstpläne nur für " + a.monate().size() + " von 12 Monaten – Arbeitstage bitte ergänzen.";
                }
            }
            var felder = new ArrayList<Feldwert>();
            for (var e : PERSONENFELDER.entrySet()) {
                String schluessel = p.id().wert() + "." + e.getKey();
                felder.add(new Feldwert(schluessel, e.getValue(), ZAHLEN.contains(e.getKey()) ? Feldart.ZAHL : Feldart.GELD,
                        vorschlag.get(e.getKey()), quelle.get(e.getKey()), "Lohnsteuerbescheinigung".equals(quelle.get(e.getKey())) ? beleg : null,
                        zahlAusSpeicher(hand.get(schluessel))));
            }
            liste.add(new Partnerangaben(p, felder, bescheinigungen.containsKey(p.id()), dienstplanHinweis));
        }

        long kinderVorschlag = menschen.stream().filter(m -> partner.stream().noneMatch(p -> p.id().equals(m.id()))).count();
        var haushalt = new ArrayList<Feldwert>();
        for (var e : HAUSHALTSFELDER.entrySet()) {
            Steuerposten.Kategorie kategorie = switch (e.getKey()) {
                case "kinderbetreuung" -> Steuerposten.Kategorie.KINDERBETREUUNG;
                case "haushaltsnah" -> Steuerposten.Kategorie.HAUSHALTSNAH;
                case "handwerker" -> Steuerposten.Kategorie.HANDWERKER;
                case "krankheit" -> Steuerposten.Kategorie.KRANKHEIT;
                case "spenden" -> Steuerposten.Kategorie.SPENDE;
                default -> null;
            };
            var passend = gezaehlt.stream().filter(x -> x.kategorie() == kategorie).toList();
            Long v = switch (e.getKey()) {
                case "kinder" -> kinderVorschlag;
                case "kindergeldMonate" -> kinderVorschlag * 12;
                default -> passend.isEmpty() ? null : passend.stream().mapToLong(SteuerbelegeSammeln.Posten::cent).sum();
            };
            String q = kategorie == null ? (v == null ? null : "Personen im Archiv") : passend.isEmpty() ? null : passend.size() + " Belegen";
            haushalt.add(new Feldwert("haushalt." + e.getKey(), e.getValue(), ZAHLEN.contains(e.getKey()) ? Feldart.ZAHL : Feldart.GELD,
                    v, q, null, zahlAusSpeicher(hand.get("haushalt." + e.getKey()))));
        }

        var personenAngaben = liste.stream().map(SteuerAusfuellhilfe::person).toList();
        Map<String, Long> h = new HashMap<>();
        haushalt.forEach(f -> h.put(f.schluessel().substring("haushalt.".length()), f.wertOderNull()));
        var angaben = new Angaben(jahr, personenAngaben, (int) (long) h.get("kinder"), (int) (long) h.get("kindergeldMonate"),
                h.get("kinderbetreuung"), h.get("haushaltsnah"), h.get("handwerker"), h.get("krankheit"), h.get("spenden"));
        return new Uebersicht(jahr, menschen, liste, haushalt, new Berechnung(regeln).vergleiche(angaben), gesammelt);
    }

    /** Speichert die Eingaben der Seite; leere Felder bedeuten „Vorschlag aus den Belegen nehmen“. */
    public void speichern(int jahr, Map<String, String> formular) {
        var werte = new HashMap<String, String>();
        formular.forEach((k, v) -> {
            if (v == null || v.isBlank()) return;
            if (k.equals("partner1") || k.equals("partner2")) {
                werte.put(k, "keine".equals(v) ? "keine" : UUID.fromString(v).toString());
                return;
            }
            String feld = k.substring(k.lastIndexOf('.') + 1);
            if (!PERSONENFELDER.containsKey(feld) && !HAUSHALTSFELDER.containsKey(feld)) return;
            werte.put(k, String.valueOf(ZAHLEN.contains(feld) ? zahl(v) : cent(v)));
        });
        speicher.speichern(jahr, werte);
    }

    private List<PersonAnsicht> partner(Map<String, String> hand, List<PersonAnsicht> menschen) {
        var gewaehlt = new ArrayList<PersonAnsicht>();
        boolean vonHand = false;
        for (int i = 1; i <= 2; i++) {
            String v = hand.get("partner" + i);
            if (v == null) continue;
            vonHand = true;
            if ("keine".equals(v)) continue;
            PersonId id = new PersonId(UUID.fromString(v));
            menschen.stream().filter(m -> m.id().equals(id)).findFirst().filter(m -> !gewaehlt.contains(m)).ifPresent(gewaehlt::add);
        }
        if (vonHand && !gewaehlt.isEmpty()) return gewaehlt;
        var mitUnterlagen = belege.mitArbeitsunterlagen();
        menschen.stream().filter(m -> mitUnterlagen.contains(m.id())).limit(2).forEach(gewaehlt::add);
        if (gewaehlt.isEmpty()) menschen.stream().limit(1).forEach(gewaehlt::add);
        return gewaehlt;
    }

    private static Angaben.Person person(Partnerangaben p) {
        return new Angaben.Person(p.person().name(), w(p, "brutto"), w(p, "lohnsteuer"), w(p, "soli"), w(p, "rvAn"), w(p, "rvAg"),
                w(p, "kv"), w(p, "pv"), w(p, "av"), w(p, "lohnersatz"), w(p, "gewinn"), (int) w(p, "km"), (int) w(p, "fahrtTage"),
                (int) w(p, "homeofficeTage"), w(p, "gewerkschaft"), w(p, "weitereWk"));
    }

    private static long w(Partnerangaben p, String feld) {
        return p.feld(feld).wertOderNull();
    }

    private static Long zahlAusSpeicher(String v) {
        return v == null ? null : Long.valueOf(v);
    }

    /** „1.234,56“, „1234,5“, „-200“ → Cent. */
    static long cent(String text) {
        String t = text.strip().replace("€", "").replace(" ", "");
        if (t.contains(",")) t = t.replace(".", "").replace(",", ".");
        else if (t.matches("-?\\d{1,3}(\\.\\d{3})+")) t = t.replace(".", "");
        try {
            return Math.round(Double.parseDouble(t) * 100);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("„" + text + "“ ist kein Betrag.");
        }
    }

    static long zahl(String text) {
        try {
            return Long.parseLong(text.strip().replace(".", ""));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("„" + text + "“ ist keine ganze Zahl.");
        }
    }
}
