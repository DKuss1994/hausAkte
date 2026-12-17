package de.hausakte.processing.application;

import de.hausakte.processing.domain.Ausrichtung;

import java.nio.file.Path;

/** Port für die OCR (Tesseract). */
public interface Texterkennung {

    Ausrichtung ausrichtung(Path bild);

    /** TSV-Ausgabe mit Wortpositionen; {@code psm} = Tesseract-Seitenmodus. */
    String tsv(Path bild, int psm);
}
