package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Einsortierung;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.profile.Dokumentart;

import java.util.List;
import java.util.Optional;

/** Alle Abhängigkeiten der Erkennung an einem Ort. */
public record ErkennungsPorts(Dokumente dokumente, Arten arten, Personen personen, Einsortierung einsortierung, Status status,
                              KlaerungRepository klaerungen, Gedaechtnis gedaechtnis, Sprachmodell sprachmodell, NeuPruefen neuPruefen) {

    public ErkennungsPorts {
        if (neuPruefen == null) neuPruefen = id -> { };
    }

    /** Ohne erneute Prüfung offener Fragen. */
    public ErkennungsPorts(Dokumente dokumente, Arten arten, Personen personen, Einsortierung einsortierung, Status status,
                           KlaerungRepository klaerungen, Gedaechtnis gedaechtnis, Sprachmodell sprachmodell) {
        this(dokumente, arten, personen, einsortierung, status, klaerungen, gedaechtnis, sprachmodell, null);
    }

    /** Ohne Sprachmodell (nur Regeln und Ähnlichkeit). */
    public ErkennungsPorts(Dokumente dokumente, Arten arten, Personen personen, Einsortierung einsortierung, Status status,
                           KlaerungRepository klaerungen, Gedaechtnis gedaechtnis) {
        this(dokumente, arten, personen, einsortierung, status, klaerungen, gedaechtnis, null, null);
    }

    @FunctionalInterface
    public interface Dokumente { Optional<DokumentDetail> finde(DokumentId id); }

    @FunctionalInterface
    public interface Arten { List<Dokumentart> alle(); }

    @FunctionalInterface
    public interface Personen { List<PersonAnsicht> alle(); }

    /** Setzt den Status nach der Erkennung: FERTIG, BITTE_BESTAETIGEN oder KLAERUNG_NOETIG. */
    @FunctionalInterface
    public interface Status { void setzen(DokumentId id, String status); }

    /** Reiht ein Dokument zur erneuten Erkennung ein (im Hintergrund, nach neuen Bestätigungen). */
    @FunctionalInterface
    public interface NeuPruefen { void einreihen(DokumentId id); }
}
