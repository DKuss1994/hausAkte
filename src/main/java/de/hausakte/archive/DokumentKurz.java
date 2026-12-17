package de.hausakte.archive;

import de.hausakte.identity.PersonId;

import java.time.Instant;
import java.util.Set;

/** Eintrag für Listen. {@code status} ist der deutsche Anzeigetext. */
public record DokumentKurz(DokumentId id, String titel, String status, Instant erfasstAm, String erfasstVon,
                           Set<PersonId> personen, String vorschauPfad) {
}
