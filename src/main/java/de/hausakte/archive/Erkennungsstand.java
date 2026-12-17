package de.hausakte.archive;

/** Öffentliche Schnittstelle: Status nach der Erkennung setzen (FERTIG, BITTE_BESTAETIGEN, KLAERUNG_NOETIG). */
@FunctionalInterface
public interface Erkennungsstand {
    void erkannt(DokumentId dokument, String status);
}
