package de.hausakte.archive;

import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;

/** Eine unverändert gespeicherte Originaldatei; {@code pfad} ist relativ zum Datenverzeichnis. */
public record OriginalDatei(int nr, String dateiname, Dateiformat format, long groesse, Pruefsumme pruefsumme, String pfad) {
}
