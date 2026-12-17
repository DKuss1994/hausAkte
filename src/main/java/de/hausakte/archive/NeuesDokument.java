package de.hausakte.archive;

import de.hausakte.identity.PersonId;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** @param stapel Fotos, die zusammen hochgeladen wurden ({@code null} = einzeln); {@code position} = Reihenfolge darin */
public record NeuesDokument(DokumentId id, String titel, Set<PersonId> personen, Instant erfasstAm, String erfasstVon,
                            List<OriginalDatei> originale, UUID stapel, int position) {

    public NeuesDokument(DokumentId id, String titel, Set<PersonId> personen, Instant erfasstAm, String erfasstVon,
                         List<OriginalDatei> originale) {
        this(id, titel, personen, erfasstAm, erfasstVon, originale, null, 0);
    }
}
