package de.hausakte.archive.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Einsortierung;
import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.domain.Dokument;
import de.hausakte.archive.domain.Ordner;
import de.hausakte.archive.domain.Ordnerbaum;
import de.hausakte.identity.PersonId;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Anwendungsfälle rund um Ordner: anlegen, umbenennen, verschieben, löschen, Dokumente einsortieren. */
public class Ablagestruktur implements Einsortierung {

    /** Ordner, die beim ersten Start angelegt werden. */
    public static final List<String> PERSONEN_ORDNER = List.of("Arbeit", "Behörden", "Gesundheit");
    public static final List<String> HAUSHALT_ORDNER = List.of("Wohnen", "Versicherungen", "Auto", "Steuern", "Verträge",
            "Rechnungen", "Bank");

    public record Person(PersonId id, String name, boolean haushalt) {
    }

    private final OrdnerRepository ordner;
    private final DokumentRepository dokumente;

    public Ablagestruktur(OrdnerRepository ordner, DokumentRepository dokumente) {
        this.ordner = ordner;
        this.dokumente = dokumente;
    }

    public Ordnerbaum baum() {
        return new Ordnerbaum(ordner.alle());
    }

    public Map<OrdnerId, Integer> anzahlJeOrdner() {
        return dokumente.anzahlJeOrdner();
    }

    public OrdnerId anlegen(OrdnerId elternteil, String name) {
        return aendern(b -> b.anlegen(elternteil, name));
    }

    public void umbenennen(OrdnerId id, String name) {
        aendern(b -> { b.umbenennen(id, name); return null; });
    }

    public void verschieben(OrdnerId id, OrdnerId ziel) {
        aendern(b -> { b.verschieben(id, ziel); return null; });
    }

    public OrdnerId loeschen(OrdnerId id) {
        Map<OrdnerId, Integer> anzahl = dokumente.anzahlJeOrdner();
        return aendern(b -> {
            OrdnerId eltern = b.finde(id).map(Ordner::elternteil).orElse(null);
            b.loeschen(id, anzahl);
            return eltern;
        });
    }

    /** Grundstruktur beim ersten Start: je Person ein Ordner mit Unterordnern, „Haushalt“ mit Haushaltsordnern. */
    public void grundstrukturAnlegen(List<Person> personen) {
        if (!ordner.alle().isEmpty()) return;
        aendern(b -> {
            for (Person p : personen) {
                OrdnerId wurzel = b.personenordner(p.id(), p.name());
                for (String name : p.haushalt() ? HAUSHALT_ORDNER : PERSONEN_ORDNER) b.anlegen(wurzel, name);
            }
            return null;
        });
    }

    public void dokumentVerschieben(DokumentId id, OrdnerId ziel) {
        Dokument d = dokument(id);
        if (ziel != null && baum().finde(ziel).isEmpty()) throw new de.hausakte.archive.domain.OrdnerFehler("Diesen Ordner gibt es nicht.");
        dokumente.speichern(d.einordnen(d.art(), ziel, d.personen()));
    }

    @Override
    public void einsortieren(DokumentId id, String art, String zielVorlage, Set<PersonId> personen, PersonId hauptperson,
                             String hauptpersonName, LocalDate datum) {
        Dokument d = dokument(id);
        LocalDate tag = datum != null ? datum : d.erfasstAm().atZone(ZoneId.of("Europe/Berlin")).toLocalDate();
        OrdnerId ziel = aendern(b -> b.sicherstellen(zielVorlage, hauptperson, hauptpersonName, tag));
        dokumente.speichern(d.einordnen(art, ziel, personen));
        if (datum != null) dokumente.datumSetzen(id, datum);
    }

    @Override
    public void alsKannWeg(DokumentId id, String art) {
        dokumente.speichern(dokument(id).kannWegMarkieren(art));
    }

    private Dokument dokument(DokumentId id) {
        return dokumente.finde(id).orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
    }

    private <T> T aendern(Function<Ordnerbaum, T> aenderung) {
        Ordnerbaum b = baum();
        T ergebnis = aenderung.apply(b);
        ordner.speichern(b.alle());
        return ergebnis;
    }
}
