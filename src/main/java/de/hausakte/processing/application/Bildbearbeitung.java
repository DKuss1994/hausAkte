package de.hausakte.processing.application;

import de.hausakte.processing.domain.Messwerte;

import java.nio.file.Path;

/** Port für die Bildverarbeitung (OpenCV). Alle Methoden schreiben neue Dateien, Originale bleiben unberührt. */
public interface Bildbearbeitung {

    Messwerte messen(Path foto);

    /** Sucht die Blattecken und entzerrt; ohne erkennbares Blatt wird das ganze Bild übernommen. */
    Entzerrung entzerren(Path foto, Path ziel);

    Path drehen(Path bild, int gradImUhrzeigersinn, Path ziel);

    /** Erzeugt die OCR-Varianten (z. B. normalisiert, schwarz-weiß, mehr Kontrast) und ein Anzeigebild. */
    Varianten varianten(Path bild, Path ordner, String praefix);

    void jpg(Path quelle, Path ziel, int maxBreite);
}
