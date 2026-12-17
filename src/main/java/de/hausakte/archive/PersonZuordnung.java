package de.hausakte.archive;

import de.hausakte.identity.PersonId;

/** Öffentliche Schnittstelle: Eine Auswertung schlägt die Person eines Dokuments vor (nur, wenn noch keine gesetzt ist). */
@FunctionalInterface
public interface PersonZuordnung {
    void personVorschlagen(DokumentId dokument, PersonId person);
}
