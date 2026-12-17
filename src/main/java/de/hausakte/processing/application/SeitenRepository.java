package de.hausakte.processing.application;

import de.hausakte.archive.DokumentId;

import java.util.List;

@FunctionalInterface
public interface SeitenRepository {
    void speichern(DokumentId dokument, List<SeitenErgebnis> seiten);
}
