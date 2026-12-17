package de.hausakte.processing.application;

import java.nio.file.Path;

public record Entzerrung(Path bild, boolean eckenGefunden) {
}
