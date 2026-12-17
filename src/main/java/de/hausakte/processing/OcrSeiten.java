package de.hausakte.processing;

import de.hausakte.archive.DokumentId;

import java.util.List;

/** Öffentliche Schnittstelle: OCR-Ergebnis je Seite. */
public interface OcrSeiten {
    List<Seite> seiten(DokumentId dokument);
}
