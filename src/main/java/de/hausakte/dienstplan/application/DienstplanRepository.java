package de.hausakte.dienstplan.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.domain.Dienstplan;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DienstplanRepository {

    record Eintrag(DokumentId dokument, LocalDate von, LocalDate bis, boolean sicher) {
    }

    void speichern(DokumentId dokument, Dienstplan plan);

    Optional<Dienstplan> finde(DokumentId dokument);

    /** Alle ausgewerteten Pläne, neueste Zeiträume zuerst. */
    List<Eintrag> alle();
}
