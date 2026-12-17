package de.hausakte.fristen.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.fristen.domain.Frist;

import java.util.List;
import java.util.UUID;

public interface FristRepository {

    record Gespeichert(UUID id, DokumentId dokument, String titel, Frist frist, boolean erledigt, boolean manuell) {
    }

    /** Ersetzt die erkannten (nicht erledigten, nicht von Hand angelegten) Fristen eines Dokuments. */
    void erkannteErsetzen(DokumentId dokument, List<Frist> fristen);

    void manuellAnlegen(DokumentId dokument, Frist frist);

    void erledigt(UUID id, boolean erledigt);

    List<Gespeichert> alle();

    List<Gespeichert> fuerDokument(DokumentId dokument);
}
