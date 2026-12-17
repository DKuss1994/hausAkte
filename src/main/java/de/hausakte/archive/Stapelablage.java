package de.hausakte.archive;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Öffentliche Schnittstelle: Fotos, die in einem Rutsch hochgeladen wurden (Stapel), und das Zusammenführen. */
public interface Stapelablage {

    Optional<UUID> stapelVon(DokumentId dokument);

    /** Dokumente des Stapels in Aufnahmereihenfolge. */
    List<DokumentId> imStapel(UUID stapel);

    /** Sind alle Fotos des Stapels gelesen (oder endgültig fehlgeschlagen)? */
    boolean stapelVerarbeitet(UUID stapel);

    /** Stapel ist geprüft: Die Dokumente gehören danach keinem Stapel mehr an. */
    void stapelAbschliessen(UUID stapel);

    /** Führt die Dokumente zum ersten zusammen (Folgeseiten) und lässt es neu lesen. */
    void zusammenfuehren(List<DokumentId> dokumente);
}
