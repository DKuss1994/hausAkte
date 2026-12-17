package de.hausakte.classification.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.classification.domain.Vorschlag;
import de.hausakte.identity.PersonId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Eine offene oder beantwortete Rückfrage zu einem Dokument. */
public record Klaerung(UUID id, DokumentId dokument, String frage, List<Vorschlag> vorschlaege, List<String> gruende,
                       Antwort antwort, Instant erstellt) {

    public record Antwort(String art, PersonId person, String von, Instant am) {
    }

    public Klaerung beantwortet(Antwort a) {
        return new Klaerung(id, dokument, frage, vorschlaege, gruende, a, erstellt);
    }
}
