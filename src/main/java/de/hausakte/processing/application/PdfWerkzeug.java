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
}
