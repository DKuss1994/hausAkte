package de.hausakte.processing;

/** Ein erkanntes Wort mit Position in Pixeln (bezogen auf das aufbereitete Seitenbild). */
public record Wort(String text, double konfidenz, int links, int oben, int breite, int hoehe,
                   int block, int absatz, int zeile) {
}
