package de.hausakte.archive;

/** Öffentliche Schnittstelle für das Modul processing: meldet den Fortschritt eines Dokuments. */
public interface VerarbeitungsStand {

    void verarbeitungBegonnen(DokumentId id);

    void verarbeitungAbgeschlossen(DokumentId id, VerarbeitungsErgebnis ergebnis);

    void verarbeitungFehlgeschlagen(DokumentId id, String grund);
}
