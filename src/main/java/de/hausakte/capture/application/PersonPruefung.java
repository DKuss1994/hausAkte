package de.hausakte.capture.application;

import de.hausakte.identity.PersonId;

@FunctionalInterface
public interface PersonPruefung {
    boolean existiert(PersonId person);
}
