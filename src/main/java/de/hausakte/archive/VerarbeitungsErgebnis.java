package de.hausakte.archive;

import java.util.List;

/** Ergebnis der Verarbeitung; Pfade relativ zum Datenverzeichnis, Konfidenz 0–100. */
public record VerarbeitungsErgebnis(String text, String pdfPfad, String vorschauPfad, List<String> warnungen,
                                    double konfidenz) {
}
