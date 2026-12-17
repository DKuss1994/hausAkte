package de.hausakte.identity;

import java.util.List;
import java.util.Optional;

/** Öffentliche Schnittstelle des Moduls identity für Personen. */
public interface Personen {

    /** Alle Personen, alphabetisch, „Haushalt“ zuletzt. */
    List<PersonAnsicht> alle();

    Optional<PersonAnsicht> finde(PersonId id);

    boolean existiert(PersonId id);
}
