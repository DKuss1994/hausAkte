package de.hausakte.capture;

import de.hausakte.archive.DokumentId;

/** Ein neues Dokument ist gespeichert und wartet auf die Verarbeitung (Bildaufbereitung, OCR, …). */
public record DokumentErfasst(DokumentId dokument) {
}
