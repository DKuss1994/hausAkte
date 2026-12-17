package de.hausakte.classification;

/** Öffentliche Schnittstelle: Anzahl offener Rückfragen (für Navigation und Startseite). */
public interface Klaerungen {
    int anzahlOffen();

    /** Automatisch eingeordnete Dokumente, die noch auf ein OK warten. */
    default int anzahlZuBestaetigen() {
        return 0;
    }
}
