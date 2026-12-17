package de.hausakte.archive.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.identity.PersonId;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Ein abgelegtes Dokument (Aggregat). Gehört keiner, einer oder mehreren Personen. */
public record Dokument(DokumentId id, String titel, Status status, Set<PersonId> personen, Instant erfasstAm,
                       String erfasstVon, List<Original> originale, Verarbeitung verarbeitung,
                       Einordnung einordnung) {

    static final String PLATZHALTER_TITEL = "Unbenanntes Dokument";

    public Dokument {
        Objects.requireNonNull(id);
        Objects.requireNonNull(status);
        Objects.requireNonNull(erfasstAm);
        titel = titel == null || titel.isBlank() ? PLATZHALTER_TITEL : titel.strip();
        personen = Set.copyOf(personen);
        originale = List.copyOf(originale);
        verarbeitung = verarbeitung == null ? Verarbeitung.LEER : verarbeitung;
        einordnung = einordnung == null ? Einordnung.OFFEN : einordnung;
        if (originale.isEmpty()) {
            throw new IllegalArgumentException("Ein Dokument braucht mindestens eine Originaldatei.");
        }
    }

    public static Dokument erfasst(DokumentId id, String titel, Set<PersonId> personen, Instant erfasstAm,
                                   String erfasstVon, List<Original> originale) {
        return new Dokument(id, titel, Status.WARTET, personen, erfasstAm, erfasstVon, originale, Verarbeitung.LEER, Einordnung.OFFEN);
    }

    /** Auch aus LAEUFT erlaubt: Nach einem Absturz beginnt die Verarbeitung erneut. */
    public Dokument verarbeitungBeginnen() {
        pruefe(status == Status.WARTET || status == Status.LAEUFT, "beginnen");
        return mit(Status.LAEUFT, verarbeitung);
    }

    public Dokument verarbeitungAbschliessen(Verarbeitung ergebnis) {
        pruefe(status == Status.LAEUFT, "abschließen");
        return mit(Status.FERTIG, ergebnis);
    }

    public Dokument verarbeitungFehlgeschlagen(String grund) {
        pruefe(status == Status.WARTET || status == Status.LAEUFT, "als fehlgeschlagen markieren");
        return mit(Status.FEHLER, verarbeitung.mitFehler(grund));
    }

    /** Ergebnis der Erkennung: fertig einsortiert, bitte bestätigen oder Rückfrage offen. */
    public Dokument erkennungAbschliessen(Status ergebnis) {
        if (ergebnis != Status.FERTIG && ergebnis != Status.BITTE_BESTAETIGEN && ergebnis != Status.KLAERUNG_NOETIG) {
            throw new IllegalArgumentException("Kein Ergebnis einer Erkennung: " + ergebnis);
        }
        pruefe(status == Status.FERTIG || status == Status.BITTE_BESTAETIGEN || status == Status.KLAERUNG_NOETIG, "einsortieren");
        return mit(ergebnis, verarbeitung);
    }

    /** Hängt die Originale weiterer Fotos als Folgeseiten an; das Ganze muss danach neu gelesen werden. */
    public Dokument anhaengen(List<Original> weitere) {
        var alle = new java.util.ArrayList<>(originale);
        int nr = originale.size();
        for (Original o : weitere) {
            alle.add(new Original(++nr, o.dateiname(), o.format(), o.groesse(), o.pruefsumme(), o.pfad()));
        }
        return new Dokument(id, titel, Status.WARTET, personen, erfasstAm, erfasstVon, alle, Verarbeitung.LEER, Einordnung.OFFEN);
    }

    public Dokument neuVerarbeiten() {
        pruefe(status != Status.WARTET && status != Status.LAEUFT, "neu starten");
        return mit(Status.WARTET, verarbeitung.mitFehler(null));
    }

    public String art() {
        return einordnung.art();
    }

    public de.hausakte.archive.OrdnerId ordner() {
        return einordnung.ordner();
    }

    public boolean kannWeg() {
        return einordnung.kannWeg();
    }

    /** Ordnet das Dokument einer Dokumentart, einem Ordner und Personen zu. */
    public Dokument einordnen(String art, de.hausakte.archive.OrdnerId ordner, Set<PersonId> neuePersonen) {
        return new Dokument(id, titel, status, neuePersonen, erfasstAm, erfasstVon, originale, verarbeitung,
                new Einordnung(art, ordner, false));
    }

    /** Für Papier, das nicht aufbewahrt werden muss (z. B. Werbung): nicht ablegen, nur markieren. */
    public Dokument kannWegMarkieren(String art) {
        return new Dokument(id, titel, status, personen, erfasstAm, erfasstVon, originale, verarbeitung,
                new Einordnung(art, null, true));
    }

    public Dokument umbenennen(String neuerTitel) {
        return new Dokument(id, neuerTitel, status, personen, erfasstAm, erfasstVon, originale, verarbeitung, einordnung);
    }

    /** Übernimmt eine erkannte Person nur, wenn noch keine zugeordnet ist (manuelle Zuordnung hat Vorrang). */
    public Dokument personVorschlagen(PersonId person) {
        if (!personen.isEmpty()) return this;
        return new Dokument(id, titel, status, Set.of(person), erfasstAm, erfasstVon, originale, verarbeitung, einordnung);
    }

    private Dokument mit(Status neuerStatus, Verarbeitung neueVerarbeitung) {
        return new Dokument(id, titel, neuerStatus, personen, erfasstAm, erfasstVon, originale, neueVerarbeitung, einordnung);
    }

    private void pruefe(boolean erlaubt, String aktion) {
        if (!erlaubt) {
            throw new IllegalStateException("Ein Dokument im Status „" + status.anzeige() + "“ kann man nicht " + aktion + ".");
        }
    }
}
