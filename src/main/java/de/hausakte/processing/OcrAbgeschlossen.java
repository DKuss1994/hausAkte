package de.hausakte.processing;

import de.hausakte.archive.DokumentId;

/** Text und Wortpositionen eines Dokuments liegen vor – Klassifizierung und Extraktion können starten. */
public record OcrAbgeschlossen(DokumentId dokument) {
}
