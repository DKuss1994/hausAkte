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
import de.hausakte.steuer.domain.VorjahresErklaerungLeser;
import de.hausakte.steuer.domain.BescheidLeser;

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
                                 String dienstplanHinweis, String gehaltHinweis) {
        Feldwert feld(String schluessel) {
            return felder.stream().filter(f -> f.schluessel().endsWith("." + schluessel)).findFirst().orElseThrow();
        }
    }

    /** Die Erklärung des Vorjahres als Vorlage: was damals angegeben wurde und was dafür dieses Jahr noch fehlt. */
    public record Vorjahr(UUID dokument, VorjahresErklaerungLeser.Erklaerung erklaerung, List<String> checkliste) {
    }

    public record Uebersicht(int jahr, List<PersonAnsicht> kandidaten, List<Partnerangaben> partner, List<Feldwert> haushalt,
                             Berechnung.Vergleich vergleich, List<PostenAnsicht> posten, Vorjahr vorjahr, String krankheitHinweis) {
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

    public record BescheidAnsicht(UUID dokument, BescheidLeser.Bescheid bescheid) {
    }

    /** Ein Bescheid mit Vergleich: zur eigenen Schätzung (falls es Regeln für das Jahr gibt) und zur abgegebenen Erklärung. */
    public record Bescheidpruefung(UUID dokument, BescheidLeser.Bescheid bescheid, Long geschaetzteSteuer, Long geschaetzteErstattung,
                                   UUID erklaerung, List<String> vergleich) {
        public Long abweichungSteuer() {
            return geschaetzteSteuer == null || bescheid.einkommensteuer() == null ? null : bescheid.einkommensteuer() - geschaetzteSteuer;
        }

        public boolean auffaellig() {
            Long a = abweichungSteuer();
            return (a != null && Math.abs(a) > 100_00) || bescheid.hinweise().stream().anyMatch(h -> h.art() == BescheidLeser.Art.ABWEICHUNG);
        }
    }

    /** Port: gesammelte Posten eines Jahres. */
    public interface Postenquelle {
        default List<BescheidAnsicht> bescheide() {
            return List.of();
        }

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

        record Text(UUID dokument, String text) {
        }

        /** Ausdrucke abgegebener Steuererklärungen (Kandidaten; das Jahr wird beim Lesen geprüft). */
        List<Text> erklaerungen();

        /** Brutto je Monat (1–12) aus den Gehaltsabrechnungen des Jahres; null = Abrechnung da, Brutto nicht lesbar. */
        default Map<PersonId, Map<Integer, Long>> gehaltBrutto(int jahr) {
            return Map.of();
        }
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
        HAUSHALTSFELDER.put("parteispenden", "Spenden an politische Parteien (50 % zurück, § 34g)");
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

    /** Alle gelesenen Bescheide, je mit Vergleich zur Schätzung und zur abgegebenen Erklärung. */
    public List<Bescheidpruefung> bescheidpruefungen() {
        var erklaerungen = belege.erklaerungen().stream()
                .flatMap(t -> VorjahresErklaerungLeser.lies(t.text()).map(e -> Map.entry(t.dokument(), e)).stream()).toList();
        var liste = new ArrayList<Bescheidpruefung>();
        for (var b : postenquelle.bescheide()) {
            int jahr = b.bescheid().jahr();
            Long steuer = null, erstattung = null;
            if (unterstuetzt(jahr)) {
                var besser = uebersicht(jahr).vergleich().besser();
                steuer = besser.einkommensteuer();
                erstattung = besser.erstattung();
            }
            var erkl = erklaerungen.stream().filter(e -> e.getValue().jahr() == jahr).findFirst();
            var vergleich = new ArrayList<String>();
            var f = java.text.NumberFormat.getNumberInstance(java.util.Locale.GERMANY);
            erkl.ifPresent(e -> {
                for (var p : e.getValue().personen()) {
                    if (p.werbungskosten() > 0) {
                        vergleich.add((p.vorname() == null ? "" : p.vorname() + ": ") + "Werbungskosten ohne Fahrten angegeben "
                                + f.format(p.werbungskosten() / 100) + " €" + (p.km() != null && p.tage() != null
                                ? ", Fahrten " + p.tage() + " Tage × " + p.km() + " km" : ""));
                    }
                }
            });
            liste.add(new Bescheidpruefung(b.dokument(), b.bescheid(), steuer, erstattung, erkl.map(Map.Entry::getKey).orElse(null), vergleich));
        }
        return liste;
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
        var gehalt = belege.gehaltBrutto(jahr);
        var gesammelt = doppelteMarkieren(postenquelle.posten(jahr));
        var gezaehlt = gesammelt.stream().filter(PostenAnsicht::zaehlt).map(PostenAnsicht::posten).toList();
        var journal = gewinne.apply(jahr);
        var vorjahrText = belege.erklaerungen().stream()
                .flatMap(t -> VorjahresErklaerungLeser.lies(t.text()).filter(e -> e.jahr() == jahr - 1).map(e -> Map.entry(t.dokument(), e)).stream())
                .findFirst();
        var vorjahr = vorjahrText.map(Map.Entry::getValue).orElse(null);
        String vorjahrQuelle = "Erklärung " + (jahr - 1);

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
            // Vorjahr als Vorlage – nur, wo es (noch) keine bessere Quelle gibt
            var vj = vorjahr == null ? Optional.<VorjahresErklaerungLeser.Person>empty() : vorjahrPerson(vorjahr, p);
            if (vj.isPresent()) {
                var v = vj.get();
                vorlage(vorschlag, quelle, "km", v.km() == null ? null : (long) v.km(), vorjahrQuelle);
                vorlage(vorschlag, quelle, "homeofficeTage", v.homeofficeTage() == null ? null : (long) v.homeofficeTage(), vorjahrQuelle);
                vorlage(vorschlag, quelle, "weitereWk", v.werbungskosten() > 0 ? v.werbungskosten() : null, vorjahrQuelle);
                vorlage(vorschlag, quelle, "gewerkschaft", v.gewerkschaft() > 0 ? v.gewerkschaft() : null, vorjahrQuelle);
                if (!tage.containsKey(p.id())) vorlage(vorschlag, quelle, "fahrtTage", v.tage() == null ? null : (long) v.tage(), vorjahrQuelle);
            }
            String dienstplanHinweis = null;
            Belege.Arbeitstage a = tage.get(p.id());
            if (a != null && a.tage() > 0) {
                vorschlag.put("fahrtTage", (long) a.tage());
                quelle.put("fahrtTage", "Dienstplan");
                var fehlend = fehlendeMonate(a.monate(), jahr);
                if (!fehlend.isEmpty()) {
                    dienstplanHinweis = "Dienstpläne fehlen für " + String.join(", ", fehlend) + " – bis dahin zählen nur "
                            + a.tage() + " Arbeitstage. Fehlende Pläne einscannen oder die Tage von Hand eintragen.";
                }
            }
            var felder = new ArrayList<Feldwert>();
            for (var e : PERSONENFELDER.entrySet()) {
                String schluessel = p.id().wert() + "." + e.getKey();
                felder.add(new Feldwert(schluessel, e.getValue(), ZAHLEN.contains(e.getKey()) ? Feldart.ZAHL : Feldart.GELD,
                        vorschlag.get(e.getKey()), quelle.get(e.getKey()), "Lohnsteuerbescheinigung".equals(quelle.get(e.getKey())) ? beleg : null,
                        zahlAusSpeicher(hand.get(schluessel))));
            }
            liste.add(new Partnerangaben(p, felder, bescheinigungen.containsKey(p.id()), dienstplanHinweis,
                    gehaltHinweis(gehalt.get(p.id()), vorschlag.get("brutto"), jahr)));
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
            if (v == null && vorjahr != null) {
                Long alt = switch (e.getKey()) {
                    case "spenden" -> vorjahr.spenden();
                    case "parteispenden" -> vorjahr.parteispenden();
                    case "kinderbetreuung" -> vorjahr.kinderbetreuung();
                    case "haushaltsnah" -> vorjahr.haushaltsnah();
                    case "handwerker" -> vorjahr.handwerker();
                    default -> 0L;
                };
                if (alt != null && alt > 0) {
                    v = alt;
                    q = vorjahrQuelle;
                }
            }
            haushalt.add(new Feldwert("haushalt." + e.getKey(), e.getValue(), ZAHLEN.contains(e.getKey()) ? Feldart.ZAHL : Feldart.GELD,
                    v, q, null, zahlAusSpeicher(hand.get("haushalt." + e.getKey()))));
        }

        var personenAngaben = liste.stream().map(SteuerAusfuellhilfe::person).toList();
        Map<String, Long> h = new HashMap<>();
        haushalt.forEach(f -> h.put(f.schluessel().substring("haushalt.".length()), f.wertOderNull()));
        var angaben = new Angaben(jahr, personenAngaben, (int) (long) h.get("kinder"), (int) (long) h.get("kindergeldMonate"),
                h.get("kinderbetreuung"), h.get("haushaltsnah"), h.get("handwerker"), h.get("krankheit"), h.get("spenden"), h.get("parteispenden"));
        Vorjahr vj = vorjahrText.map(x -> new Vorjahr(x.getKey(), x.getValue(), checkliste(x.getValue(), jahr, gezaehlt))).orElse(null);
        var vergleich = new Berechnung(regeln).vergleiche(angaben);
        return new Uebersicht(jahr, menschen, liste, haushalt, vergleich, gesammelt, vj, krankheitHinweis(vergleich, angaben));
    }

    private static final String[] MONATE = {"Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September",
            "Oktober", "November", "Dezember"};

    /** Monate des Jahres ohne Beleg – im laufenden Jahr nur bis zum Vormonat (der aktuelle kann noch kommen). */
    static List<String> fehlendeMonate(java.util.Collection<Integer> vorhanden, int jahr) {
        var heute = java.time.LocalDate.now();
        int bis = jahr < heute.getYear() ? 12 : jahr == heute.getYear() ? heute.getMonthValue() - 1 : 0;
        var fehlt = new ArrayList<String>();
        for (int m = 1; m <= bis; m++) if (!vorhanden.contains(m)) fehlt.add(MONATE[m - 1]);
        return fehlt;
    }

    /** Gehaltsabrechnungen des Jahres gegen die Lohnsteuerbescheinigung: fehlende Monate, unlesbare Abrechnungen, Abweichung. */
    static String gehaltHinweis(Map<Integer, Long> monate, Long lohnsteuerbescheinigung, int jahr) {
        if (monate == null || monate.isEmpty()) return null;
        var f = java.text.NumberFormat.getNumberInstance(java.util.Locale.GERMANY);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        long summe = monate.values().stream().filter(java.util.Objects::nonNull).mapToLong(Long::longValue).sum();
        long unlesbar = monate.values().stream().filter(java.util.Objects::isNull).count();
        var sb = new StringBuilder("Gehaltsabrechnungen " + jahr + ": " + monate.size() + " Monate im Archiv");
        var fehlend = fehlendeMonate(monate.keySet(), jahr);
        if (!fehlend.isEmpty()) sb.append(", es fehlen ").append(String.join(", ", fehlend));
        if (unlesbar > 0) sb.append(", ").append(unlesbar).append(" ohne lesbares Brutto (unter „Gehalt“ nachtragen)");
        sb.append(". Summe Brutto ").append(f.format(summe / 100.0)).append(" €");
        if (lohnsteuerbescheinigung != null && lohnsteuerbescheinigung > 0) {
            long diff = lohnsteuerbescheinigung - summe;
            sb.append("; Lohnsteuerbescheinigung ").append(f.format(lohnsteuerbescheinigung / 100.0)).append(" €");
            if (Math.abs(diff) > Math.max(100_00, lohnsteuerbescheinigung / 100)) {
                sb.append(" – Abweichung ").append(f.format(diff / 100.0)).append(" € (fehlende oder falsch gelesene Abrechnungen? "
                        + "Steuerfreie Zuschläge stehen nicht in der Bescheinigung)");
            } else {
                sb.append(" – passt");
            }
        }
        return sb.append('.').toString();
    }

    /** Lohnt sich das Sammeln von Krankheitskosten? Vergleich mit der zumutbaren Belastung (§ 33 Abs. 3). */
    static String krankheitHinweis(Berechnung.Vergleich v, Angaben a) {
        var e = v.zusammen();
        long einkuenfte = e.schritte().stream().filter(s -> s.text().endsWith("Summe der Einkünfte")).mapToLong(Berechnung.Schritt::cent)
                .findFirst().orElse(0);
        if (einkuenfte <= 0) return null;
        long zumutbar = Berechnung.zumutbareBelastung(einkuenfte, a.kinder(), a.partner().size() == 2);
        var f = java.text.NumberFormat.getNumberInstance(java.util.Locale.GERMANY);
        f.setMaximumFractionDigits(0);
        String grenze = f.format(zumutbar / 100.0);
        if (a.krankheitskosten() > zumutbar) {
            return "Krankheitskosten " + f.format(a.krankheitskosten() / 100.0) + " € liegen über der zumutbaren Belastung von " + grenze
                    + " € – " + f.format((a.krankheitskosten() - zumutbar) / 100.0) + " € wirken sich aus. Weiter sammeln lohnt sich.";
        }
        return "Krankheitskosten wirken sich erst über der zumutbaren Belastung von etwa " + grenze + " € aus (bisher "
                + f.format(a.krankheitskosten() / 100.0) + " €). Lohnt sich nur bei größeren Ausgaben wie Zahnersatz, Brille oder Reha – "
                + "kleine Rechnungen muss niemand sammeln.";
    }

    private static void vorlage(Map<String, Long> vorschlag, Map<String, String> quelle, String feld, Long wert, String q) {
        if (wert == null || vorschlag.containsKey(feld)) return;
        vorschlag.put(feld, wert);
        quelle.put(feld, q);
    }

    /** Person der Vorjahreserklärung zur Person in hausAkte – über den Vornamen. */
    private static Optional<VorjahresErklaerungLeser.Person> vorjahrPerson(VorjahresErklaerungLeser.Erklaerung e, PersonAnsicht p) {
        String vorname = p.name().strip().split("\\s+")[0];
        return e.person(vorname);
    }

    /** Was im Vorjahr angegeben wurde, wofür es dieses Jahr noch keinen Beleg gibt. */
    static List<String> checkliste(VorjahresErklaerungLeser.Erklaerung e, int jahr, List<SteuerbelegeSammeln.Posten> gesammelt) {
        var liste = new ArrayList<String>();
        java.util.function.Predicate<Steuerposten.Kategorie> fehlt = k -> gesammelt.stream().noneMatch(x -> x.kategorie() == k);
        var f = java.text.NumberFormat.getNumberInstance(java.util.Locale.GERMANY);
        if (e.parteispenden() > 0) liste.add("Parteispende " + e.jahr() + ": " + f.format(e.parteispenden() / 100) + " € – Spendenbestätigung " + jahr + " ins Archiv legen");
        if (e.spenden() > 0 && fehlt.test(Steuerposten.Kategorie.SPENDE)) {
            liste.add("Spenden " + e.jahr() + ": " + f.format(e.spenden() / 100) + " € – Zuwendungsbestätigungen " + jahr + " fehlen noch");
        }
        if (e.kinderbetreuung() > 0 && fehlt.test(Steuerposten.Kategorie.KINDERBETREUUNG)) {
            liste.add("Kinderbetreuung " + e.jahr() + ": " + f.format(e.kinderbetreuung() / 100) + " € – Kita-Bescheid " + jahr + " fehlt noch");
        }
        if ((e.haushaltsnah() > 0 || e.handwerker() > 0) && fehlt.test(Steuerposten.Kategorie.HAUSHALTSNAH)) {
            liste.add("Haushaltsnahe Aufwendungen " + e.jahr() + " – Nebenkostenabrechnung " + jahr + " fehlt noch");
        }
        for (var p : e.personen()) {
            for (var x : p.posten()) {
                liste.add((p.vorname() == null ? "" : p.vorname() + ": ") + x.bezeichnung() + " (" + f.format(x.cent() / 100) + " € in " + e.jahr()
                        + ") – auch " + jahr + "?");
            }
        }
        return liste;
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
