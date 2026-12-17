package de.hausakte.classification.application;

import de.hausakte.archive.DokumentId;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KlaerungRepository {
    void speichern(Klaerung klaerung);

    Optional<Klaerung> finde(UUID id);

    List<Klaerung> offene();

    Optional<Klaerung> offeneFuer(DokumentId dokument);
}
