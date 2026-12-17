package de.hausakte.processing;

import java.util.List;

/** Eine verarbeitete Seite: Seitenbild (relativ zum Datenverzeichnis) und erkannte Wörter mit Positionen. */
public record Seite(int nr, String bildPfad, List<Wort> woerter) {
}
