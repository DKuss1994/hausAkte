package de.hausakte.archive.domain;

import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;

public record Original(int nr, String dateiname, Dateiformat format, long groesse, Pruefsumme pruefsumme, String pfad) {
}
