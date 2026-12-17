package de.hausakte.archive.application;

import de.hausakte.archive.domain.Ordner;

import java.util.List;

public interface OrdnerRepository {

    List<Ordner> alle();

    /** Speichert den ganzen Baum: neue und geänderte Ordner, entfernte werden gelöscht. */
    void speichern(List<Ordner> alle);
}
