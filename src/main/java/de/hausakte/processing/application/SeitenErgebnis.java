package de.hausakte.processing.application;

import de.hausakte.processing.domain.OcrLesung;
import de.hausakte.processing.domain.Warnung;

import java.util.List;

/** Ergebnis je Seite; {@code bildPfad} relativ zum Datenverzeichnis. */
public record SeitenErgebnis(int nr, String bildPfad, List<Warnung> warnungen, boolean eckenGefunden, int drehung,
                             OcrLesung lesung) {
}
