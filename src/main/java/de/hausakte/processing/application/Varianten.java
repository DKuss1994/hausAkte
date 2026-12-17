package de.hausakte.processing.application;

import java.nio.file.Path;
import java.util.List;

/** @param anzeige das Bild für Ansicht und PDF (gut lesbar für Menschen) */
public record Varianten(Path anzeige, List<Variante> liste) {
}
