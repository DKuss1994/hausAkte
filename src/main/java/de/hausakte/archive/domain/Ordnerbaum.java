package de.hausakte.archive.domain;

import de.hausakte.archive.OrdnerId;
import de.hausakte.identity.PersonId;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Alle Ordner als Baum (beliebig tief). Prüft Namen, Verschieben und Löschen; legt Zielpfade bei Bedarf an. */
public class Ordnerbaum {

    public static final String UNSORTIERT = "Unsortiert";
    private static final Collator DEUTSCH = Collator.getInstance(Locale.GERMANY);

    private final Map<OrdnerId, Ordner> ordner = new LinkedHashMap<>();

    public Ordnerbaum(List<Ordner> vorhandene) {
        vorhandene.forEach(o -> ordner.put(o.id(), o));
    }

    public List<Ordner> alle() {
        return List.copyOf(ordner.values());
    }

    public Optional<Ordner> finde(OrdnerId id) {
        return Optional.ofNullable(ordner.get(id));
    }

    public List<Ordner> kinder(OrdnerId elternteil) {
        return ordner.values().stream().filter(o -> Objects.equals(o.elternteil(), elternteil))
                .sorted(Comparator.comparing(Ordner::name, DEUTSCH)).toList();
    }

    public OrdnerId anlegen(OrdnerId elternteil, String name) {
        String n = gueltigerName(name);
        if (elternteil != null && !ordner.containsKey(elternteil)) throw new OrdnerFehler("Den übergeordneten Ordner gibt es nicht.");
        pruefeEindeutig(elternteil, n, null);
        var neu = new Ordner(OrdnerId.neu(), elternteil, n, null);
        ordner.put(neu.id(), neu);
        return neu.id();
    }

    /** Der oberste Ordner einer Person; wird bei Bedarf angelegt. */
    public OrdnerId personenordner(PersonId person, String name) {
        return ordner.values().stream().filter(o -> person.equals(o.person())).map(Ordner::id).findFirst().orElseGet(() -> {
            String n = gueltigerName(name);
            var vorhanden = kinder(null).stream().filter(o -> o.name().equalsIgnoreCase(n) && o.person() == null).findFirst();
            var o = vorhanden.map(v -> new Ordner(v.id(), null, v.name(), person)).orElseGet(() -> new Ordner(OrdnerId.neu(), null, n, person));
            ordner.put(o.id(), o);
            return o.id();
        });
    }

    public void umbenennen(OrdnerId id, String name) {
        Ordner o = holen(id);
        String n = gueltigerName(name);
        pruefeEindeutig(o.elternteil(), n, id);
        ordner.put(id, new Ordner(id, o.elternteil(), n, o.person()));
    }

    public void verschieben(OrdnerId id, OrdnerId ziel) {
        Ordner o = holen(id);
        for (OrdnerId z = ziel; z != null; z = holen(z).elternteil()) {
            if (z.equals(id)) throw new OrdnerFehler("Ein Ordner kann nicht in sich selbst oder einen seiner Unterordner verschoben werden.");
        }
        pruefeEindeutig(ziel, o.name(), id);
        ordner.put(id, new Ordner(id, ziel, o.name(), ziel == null ? o.person() : null));
    }

    public String pfad(OrdnerId id) {
        var teile = new ArrayList<String>();
        for (OrdnerId z = id; z != null; z = holen(z).elternteil()) teile.addFirst(holen(z).name());
        return String.join(" / ", teile);
    }

    /** Ordner mit allen Unterordnern (Kette von oben nach unten für die Brotkrumen-Navigation). */
    public List<Ordner> kette(OrdnerId id) {
        var kette = new ArrayList<Ordner>();
        for (OrdnerId z = id; z != null; z = holen(z).elternteil()) kette.addFirst(holen(z));
        return kette;
    }

    public List<OrdnerId> mitUnterordnern(OrdnerId id) {
        var ergebnis = new ArrayList<OrdnerId>();
        ergebnis.add(id);
        for (Ordner k : kinder(id)) ergebnis.addAll(mitUnterordnern(k.id()));
        return ergebnis;
    }

    public int anzahlMitUnterordnern(OrdnerId id, Map<OrdnerId, Integer> direkt) {
        return mitUnterordnern(id).stream().mapToInt(o -> direkt.getOrDefault(o, 0)).sum();
    }

    public void pruefeLoeschbar(OrdnerId id, Map<OrdnerId, Integer> direkt) {
        int anzahl = anzahlMitUnterordnern(id, direkt);
        if (anzahl > 0) throw new OrdnerFehler("Der Ordner enthält noch " + anzahl + " Dokumente.");
    }

    /** Löscht den Ordner samt (leeren) Unterordnern; liefert die gelöschten Ordner. */
    public List<OrdnerId> loeschen(OrdnerId id, Map<OrdnerId, Integer> direkt) {
        pruefeLoeschbar(id, direkt);
        List<OrdnerId> weg = mitUnterordnern(id);
        weg.forEach(ordner::remove);
        return weg;
    }

    /**
     * Löst eine Zielordner-Vorlage wie „{person}/Arbeit/Gehaltsabrechnungen/{jahr}“ auf und legt fehlende Ordner an.
     * Ohne bekannte Person beginnt „{person}“ im Ordner „Unsortiert“.
     */
    public OrdnerId sicherstellen(String vorlage, PersonId person, String personName, LocalDate datum) {
        String[] teile = vorlage.strip().split("\\s*/\\s*");
        OrdnerId aktuell = null;
        int start = 0;
        if (teile.length > 0 && teile[0].equals("{person}")) {
            aktuell = person != null ? personenordner(person, personName) : unterordner(null, UNSORTIERT);
            start = 1;
        }
        for (int i = start; i < teile.length; i++) {
            if (teile[i].isBlank()) continue;
            String name = teile[i].replace("{jahr}", String.valueOf(datum.getYear()))
                    .replace("{monat}", "%02d".formatted(datum.getMonthValue()));
            aktuell = unterordner(aktuell, name);
        }
        if (aktuell == null) throw new OrdnerFehler("Die Zielordner-Vorlage „" + vorlage + "“ ist leer.");
        return aktuell;
    }

    private OrdnerId unterordner(OrdnerId elternteil, String name) {
        String n = gueltigerName(name);
        return kinder(elternteil).stream().filter(o -> o.name().equalsIgnoreCase(n)).map(Ordner::id).findFirst()
                .orElseGet(() -> anlegen(elternteil, n));
    }

    private Ordner holen(OrdnerId id) {
        Ordner o = ordner.get(id);
        if (o == null) throw new OrdnerFehler("Diesen Ordner gibt es nicht.");
        return o;
    }

    private void pruefeEindeutig(OrdnerId elternteil, String name, OrdnerId ausser) {
        boolean doppelt = ordner.values().stream().anyMatch(o -> Objects.equals(o.elternteil(), elternteil)
                && o.name().equalsIgnoreCase(name) && !o.id().equals(ausser));
        if (doppelt) throw new OrdnerFehler("Den Ordner „" + name + "“ gibt es hier schon.");
    }

    static String gueltigerName(String name) {
        String n = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new OrdnerFehler("Bitte einen Ordnernamen angeben.");
        if (n.contains("/")) throw new OrdnerFehler("Ein Ordnername darf keinen Schrägstrich enthalten.");
        if (n.length() > 80) throw new OrdnerFehler("Der Ordnername ist zu lang (höchstens 80 Zeichen).");
        return n;
    }
}
