package de.hausakte.archive.application;

import java.util.List;

/** Port: Dateien und Ordner (relativ zum Datenverzeichnis) entfernen. */
@FunctionalInterface
public interface Dateiablage {
    void loeschen(List<String> relativePfade);
}
