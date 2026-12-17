package de.hausakte.processing;

import java.util.List;

/**
 * Liest einen kleinen Bereich (z. B. eine Tabellenzelle) mehrfach mit verschiedenen Einstellungen nach.
 * Liefert alle Lesungen – die Auswertung entscheidet per Mehrheit.
 */
public interface Zellenleser {
    List<String> lesen(String seitenbildPfad, Bereich bereich, String erlaubteZeichen);
}
