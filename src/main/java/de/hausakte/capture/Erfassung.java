package de.hausakte.capture;

import de.hausakte.identity.PersonId;

import java.util.Optional;
import java.util.UUID;

/** Öffentliche Schnittstelle: eine Datei (z. B. eine erzeugte Rechnung) wie einen Upload ins Archiv übernehmen. */
public interface Erfassung {
    /** @return die neue Dokument-ID; leer, wenn die Datei abgelehnt wurde */
    Optional<UUID> uebernehmen(String dateiname, byte[] inhalt, Optional<PersonId> person, String benutzer);
}
