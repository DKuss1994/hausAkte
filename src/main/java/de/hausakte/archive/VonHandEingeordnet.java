package de.hausakte.archive;

import de.hausakte.identity.PersonId;

/** Jemand hat ein Dokument von Hand eingeordnet – die Erkennung lernt daraus. */
public record VonHandEingeordnet(DokumentId dokument, String art, PersonId person) {
}
