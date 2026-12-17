package de.hausakte.identity.application;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.domain.Person;

import java.util.List;
import java.util.Optional;

public interface PersonRepository {
    void speichern(Person person);

    Optional<Person> finde(PersonId id);

    Optional<Person> findeNachName(String name);

    List<Person> alle();
}
