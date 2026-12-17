package de.hausakte.dienstplan.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;

import java.util.Optional;

@FunctionalInterface
public interface Dokumentquelle {
    Optional<DokumentDetail> finde(DokumentId id);
}
