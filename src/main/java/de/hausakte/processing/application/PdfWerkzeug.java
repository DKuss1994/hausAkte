package de.hausakte.processing.application;

import java.nio.file.Path;
import java.util.List;

public interface PdfWerkzeug {

    /** Vorhandener Text je Seite (leer bei gescannten Seiten). */
    List<String> textJeSeite(Path pdf);

    /** Seiten als Bilder (300 dpi). */
    List<Path> rasterisieren(Path pdf, Path ordner);

    /** Erzeugt aus Seitenbildern ein durchsuchbares PDF. */
    void durchsuchbar(List<Path> bilder, Path ziel);

    /** Wandelt eine Büro-Datei (Excel, Word, CSV …) mit LibreOffice in ein PDF um. */
    default void ausBuero(Path original, Path ziel) {
        throw new UnsupportedOperationException("Büro-Dateien werden hier nicht unterstützt.");
    }
}
