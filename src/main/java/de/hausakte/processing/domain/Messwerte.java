package de.hausakte.processing.domain;

/**
 * Messwerte eines Fotos (auf einheitliche Größe skaliert gemessen).
 *
 * @param schaerfe   Varianz des Laplace-Filters – je höher, desto schärfer
 * @param helligkeit mittlerer Grauwert 0–255
 * @param kontrast   Standardabweichung der Grauwerte
 */
public record Messwerte(double schaerfe, double helligkeit, double kontrast) {
}
