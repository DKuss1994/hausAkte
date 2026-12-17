package de.hausakte.dienstplan.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Ein ausgewerteter Dienstplan. Unsichere Werte sind markiert; Hinweise beschreiben, was nicht zusammenpasst.
 * Nie wird still „korrigiert“: Entweder stimmt eine Zeile nachweislich, oder sie ist markiert.
 */
public record Dienstplan(PlanKopf kopf, LocalDate von, LocalDate bis, List<DienstplanZeile> zeilen,
                         List<LocalDate> gesehen, List<Hinweis> hinweisListe) {

    static final Set<Integer> ERLAUBTE_PAUSEN = Set.of(0, 30, 45, 60);
    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.");

    public Dienstplan {
        zeilen = List.copyOf(zeilen);
        gesehen = List.copyOf(gesehen);
        hinweisListe = List.copyOf(hinweisListe);
    }

    // ---------------------------------------------------------------------------------------------------- Auswerten

    public static Dienstplan auswerten(PlanKopf kopf, Rohtabelle tabelle, int jahrHinweis, Dienstnamen namen) {
        int jahr = jahrBestimmen(kopf, tabelle, jahrHinweis);
        List<LocalDate> geparst = new ArrayList<>();
        for (MonthDay md : tabelle.datumszeilen()) geparst.add(md == null ? null : datum(md, kopf, jahr));
        List<LocalDate> korrigiert = new ArrayList<>(geparst);

        var zeilen = new ArrayList<DienstplanZeile>();
        for (Rohzeile r : tabelle.zeilen()) {
            Set<Feld> unsicher = r.unsicher().isEmpty() ? EnumSet.noneOf(Feld.class) : EnumSet.copyOf(r.unsicher());
            LocalDate gelesen = r.tagMonat() != null ? datum(r.tagMonat(), kopf, jahr) : null;
            LocalDate ausNachbarn = ausNachbarn(geparst, r.index());
            boolean gelesenPasst = gelesen != null && (r.wochentag() == null || r.wochentag().tag() == gelesen.getDayOfWeek());
            boolean nachbarPasst = ausNachbarn != null && (r.wochentag() == null || r.wochentag().tag() == ausNachbarn.getDayOfWeek());
            LocalDate datum = gelesen;
            if (!gelesenPasst && nachbarPasst) {
                datum = ausNachbarn; // unlesbar oder verlesen – Nachbarzeilen und Wochentag belegen das richtige Datum
                unsicher.remove(Feld.DATUM);
            } else if (gelesenPasst && r.wochentag() != null) {
                unsicher.remove(Feld.DATUM);
            }
            if (r.index() < korrigiert.size()) korrigiert.set(r.index(), datum);
            String dienst = r.dienst();
            if (!namen.istLeer()) {
                var bekannt = namen.finde(dienst);
                if (bekannt.isPresent()) dienst = bekannt.get();
                else unsicher.add(Feld.DIENST);
            }
            if (dienst == null) unsicher.add(Feld.DIENST);
            String auftrag = r.auftrag() == null ? null : namen.finde(r.auftrag()).orElse(r.auftrag());
            zeilen.add(new DienstplanZeile(datum, r.wochentag(), r.art(), dienst, r.beginn(), r.ende(), r.stundenMin(), auftrag,
                    r.taetigkeit(), r.bemerkung(), unsicher, false, r.zellen()));
        }
        List<LocalDate> gesehen = ergaenzen(korrigiert).stream().filter(Objects::nonNull).toList();
        LocalDate von = kopf.von() != null ? kopf.von() : gesehen.stream().min(LocalDate::compareTo).orElse(null);
        LocalDate bis = kopf.bis() != null ? kopf.bis() : gesehen.stream().max(LocalDate::compareTo).orElse(null);
        return new Dienstplan(kopf, von, bis, zeilen, gesehen, List.of()).pruefen();
    }

    private static LocalDate datum(MonthDay md, PlanKopf kopf, int jahr) {
        if (kopf.von() != null) {
            int j = kopf.von().getYear() + (md.getMonthValue() < kopf.von().getMonthValue() ? 1 : 0);
            return md.atYear(j);
        }
        return md.atYear(jahr);
    }

    /** Ohne Zeitraum im Kopf: das Jahr, in dem die gedruckten Wochentage zu den Daten passen. */
    private static int jahrBestimmen(PlanKopf kopf, Rohtabelle tabelle, int jahrHinweis) {
        if (kopf.von() != null) return kopf.von().getYear();
        int basis = kopf.erstelltAm() != null ? kopf.erstelltAm().getYear() : jahrHinweis;
        int bestes = basis, bestePunkte = -1;
        for (int jahr : List.of(basis, basis + 1, basis - 1)) {
            int punkte = 0;
            for (Rohzeile r : tabelle.zeilen()) {
                if (r.tagMonat() != null && r.wochentag() != null && r.tagMonat().atYear(jahr).getDayOfWeek() == r.wochentag().tag()) {
                    punkte++;
                }
            }
            if (punkte > bestePunkte) {
                bestes = jahr;
                bestePunkte = punkte;
            }
        }
        return bestes;
    }

    /** Datum an Position i laut den nächsten lesbaren Nachbarn davor und danach – nur wenn beide übereinstimmen. */
    private static LocalDate ausNachbarn(List<LocalDate> tage, int i) {
        if (i < 0 || i >= tage.size()) return null;
        int vor = i - 1, nach = i + 1;
        while (vor >= 0 && tage.get(vor) == null) vor--;
        while (nach < tage.size() && tage.get(nach) == null) nach++;
        if (vor < 0 || nach >= tage.size()) return null;
        LocalDate ausVor = tage.get(vor).plusDays(i - vor);
        return ausVor.equals(tage.get(nach).minusDays(nach - i)) ? ausVor : null;
    }

    /** Unlesbare Daten ergänzen, wenn die Nachbarzeilen davor und danach eindeutig dazu passen. */
    private static List<LocalDate> ergaenzen(List<LocalDate> tage) {
        var ergebnis = new ArrayList<>(tage);
        for (int i = 0; i < tage.size(); i++) {
            if (tage.get(i) != null) continue;
            int vor = i - 1, nach = i + 1;
            while (vor >= 0 && tage.get(vor) == null) vor--;
            while (nach < tage.size() && tage.get(nach) == null) nach++;
            if (vor < 0 || nach >= tage.size()) continue;
            LocalDate ausVor = tage.get(vor).plusDays(i - vor);
            LocalDate ausNach = tage.get(nach).minusDays(nach - i);
            if (ausVor.equals(ausNach)) ergebnis.set(i, ausVor);
        }
        return ergebnis;
    }

    // ------------------------------------------------------------------------------------------------------ Prüfen

    /** Wendet alle Prüfregeln an: Zeilenregeln ergänzen Markierungen, Hinweise werden neu berechnet. */
    Dienstplan pruefen() {
        var geprueft = new ArrayList<DienstplanZeile>();
        var hinweise = new ArrayList<Hinweis>();
        var daten = new HashSet<LocalDate>();
        for (DienstplanZeile z : zeilen) {
            Set<Feld> unsicher = z.unsicher().isEmpty() ? EnumSet.noneOf(Feld.class) : EnumSet.copyOf(z.unsicher());
            if (z.datum() == null) unsicher.add(Feld.DATUM);
            else {
                if (z.wochentag() != null && z.wochentag().tag() != z.datum().getDayOfWeek()) unsicher.add(Feld.DATUM);
                if ((von != null && z.datum().isBefore(von)) || (bis != null && z.datum().isAfter(bis))) unsicher.add(Feld.DATUM);
                if (!daten.add(z.datum())) {
                    hinweise.add(new Hinweis("Der " + TAG.format(z.datum()) + " kommt doppelt vor.", true));
                    unsicher.add(Feld.DATUM);
                }
            }
            if (z.istDienst()) {
                if (z.beginn() == null || z.ende() == null) unsicher.add(Feld.ZEIT);
                if (z.stundenMin() == null) unsicher.add(Feld.STUNDEN);
                Integer pause = z.pauseMin();
                if (pause != null && !ERLAUBTE_PAUSEN.contains(pause)) {
                    unsicher.add(Feld.ZEIT);
                    unsicher.add(Feld.STUNDEN);
                }
            }
            geprueft.add(z.mitUnsicher(unsicher));
        }
        if (von != null && bis != null) {
            var gesehenSet = new HashSet<>(gesehen);
            for (LocalDate t = von; !t.isAfter(bis); t = t.plusDays(1)) {
                if (!gesehenSet.contains(t)) hinweise.add(new Hinweis("Für den " + TAG.format(t) + " wurde keine Zeile gelesen.", true));
            }
        }
        int summe = geprueft.stream().filter(DienstplanZeile::istDienst).mapToInt(z -> z.stundenMin() == null ? 0 : z.stundenMin()).sum();
        long dienste = geprueft.stream().filter(DienstplanZeile::istDienst).count();
        if (kopf.gesamtzeitMinuten() != null && summe != kopf.gesamtzeitMinuten()) {
            hinweise.add(new Hinweis("Summe der Stunden " + Zeitangaben.hhmm(summe) + " passt nicht zur Gesamtzeit "
                    + Zeitangaben.hhmm(kopf.gesamtzeitMinuten()) + " laut Plan.", true));
        }
        if (kopf.arbeitstage() != null && dienste != kopf.arbeitstage()) {
            hinweise.add(new Hinweis("Gezählt: " + dienste + " Dienste, laut Plan " + kopf.arbeitstage() + " Arbeitstage.", true));
        }
        if (kopf.industrie() != null && kopf.gesamtzeitMinuten() != null
                && Math.abs(kopf.industrie().doubleValue() * 60 - kopf.gesamtzeitMinuten()) > 1) {
            hinweise.add(new Hinweis("Laut Plan passen „Gesamtzeit“ " + Zeitangaben.hhmm(kopf.gesamtzeitMinuten())
                    + " und „Industrie“ " + kopf.industrie().toPlainString().replace('.', ',')
                    + " Std. nicht zusammen – ggf. beim Arbeitgeber nachfragen.", false));
        }
        return new Dienstplan(kopf, von, bis, geprueft, gesehen, hinweise);
    }

    // ---------------------------------------------------------------------------------------------------- Ändern

    public Dienstplan korrigieren(LocalDate datum, Korrektur k) {
        DienstplanZeile z = zeile(datum);
        String dienst = k.dienst() != null ? leerZuNull(k.dienst()) : z.dienst();
        LocalTime beginn = k.beginn() != null ? uhrzeit(k.beginn()) : z.beginn();
        LocalTime ende = k.ende() != null ? uhrzeit(k.ende()) : z.ende();
        Integer stunden = k.stunden() != null ? stunden(k.stunden()) : z.stundenMin();
        String bemerkung = k.bemerkung() != null ? leerZuNull(k.bemerkung()) : z.bemerkung();
        boolean ganztags = beginn == null && ende == null;
        var neu = new DienstplanZeile(datum, z.wochentag(), ganztags ? ZeilenArt.GANZTAGS : ZeilenArt.DIENST, dienst, beginn, ende,
                ganztags ? null : stunden, z.auftrag(), z.taetigkeit(), bemerkung, Set.of(), true, z.zellen());
        return ersetzen(datum, neu).pruefen();
    }

    /** Übernimmt nachgelesene Werte einer Zeile; Zeit und Stunden gelten danach als gelesen (die Regeln prüfen erneut). */
    public Dienstplan nachgelesen(LocalDate datum, LocalTime beginn, LocalTime ende, Integer stundenMin) {
        DienstplanZeile z = zeile(datum);
        Set<Feld> rest = z.unsicher().isEmpty() ? EnumSet.noneOf(Feld.class) : EnumSet.copyOf(z.unsicher());
        rest.remove(Feld.ZEIT);
        rest.remove(Feld.STUNDEN);
        var neu = new DienstplanZeile(datum, z.wochentag(), z.art(), z.dienst(), beginn, ende, stundenMin, z.auftrag(),
                z.taetigkeit(), z.bemerkung(), rest, z.korrigiert(), z.zellen());
        return ersetzen(datum, neu).pruefen();
    }

    /** Markiert die Stunden dieser Tage als „bitte prüfen“ (wenn die Summe nicht aufgeht). */
    public Dienstplan stundenMarkieren(Collection<LocalDate> tage) {
        var neu = zeilen.stream().map(z -> {
            if (!tage.contains(z.datum()) || z.korrigiert()) return z;
            Set<Feld> f = z.unsicher().isEmpty() ? EnumSet.noneOf(Feld.class) : EnumSet.copyOf(z.unsicher());
            f.add(Feld.STUNDEN);
            return z.mitUnsicher(f);
        }).toList();
        return new Dienstplan(kopf, von, bis, neu, gesehen, hinweisListe);
    }

    // ------------------------------------------------------------------------------------------------- Abfragen

    public boolean istSicher() {
        return zeilen.stream().allMatch(z -> z.unsicher().isEmpty()) && hinweisListe.stream().noneMatch(Hinweis::blockierend);
    }

    public List<String> hinweise() {
        return hinweisListe.stream().map(Hinweis::text).toList();
    }

    public boolean summeStimmt() {
        return kopf.gesamtzeitMinuten() == null || summeMinuten() == kopf.gesamtzeitMinuten();
    }

    public int summeMinuten() {
        return zeilen.stream().filter(DienstplanZeile::istDienst).mapToInt(z -> z.stundenMin() == null ? 0 : z.stundenMin()).sum();
    }

    public DienstplanZeile zeile(LocalDate datum) {
        return zeilen.stream().filter(z -> datum.equals(z.datum())).findFirst()
                .orElseThrow(() -> new UngueltigeEingabe("Für den " + TAG.format(datum) + " gibt es keinen Eintrag."));
    }

    private Dienstplan ersetzen(LocalDate datum, DienstplanZeile neu) {
        var liste = zeilen.stream().map(z -> datum.equals(z.datum()) ? neu : z).toList();
        return new Dienstplan(kopf, von, bis, liste, gesehen, hinweisListe);
    }

    private static LocalTime uhrzeit(String text) {
        if (text.isBlank()) return null;
        return Zeitangaben.uhrzeit(text).orElseThrow(() ->
                new UngueltigeEingabe("Ungültige Uhrzeit „" + text.strip() + "“ – bitte als HH:MM eingeben, z. B. 14:30."));
    }

    private static Integer stunden(String text) {
        if (text.isBlank()) return null;
        return Zeitangaben.dauerMinuten(text).orElseThrow(() ->
                new UngueltigeEingabe("Ungültige Stunden „" + text.strip() + "“ – bitte als H:MM eingeben, z. B. 9:30."));
    }

    private static String leerZuNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
