package de.hausakte.capture.application;

import de.hausakte.shared.Pruefsumme;

/** Eine vorläufig gespeicherte Datei mit Prüfsumme und den ersten Bytes zur Formaterkennung. */
public record Zwischenablage(String referenz, Pruefsumme pruefsumme, long groesse, byte[] kopf) {
}
