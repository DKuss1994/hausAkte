package de.hausakte.identity.domain;

import de.hausakte.identity.PersonId;

import java.util.Objects;

public record Person(PersonId id, String name, PersonArt art) {

    public Person {
        Objects.requireNonNull(id);
        Objects.requireNonNull(art);
        name = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new IdentitaetsFehler("Bitte einen Namen angeben.");
        }
    }

    public static Person neu(String name, PersonArt art) {
        return new Person(PersonId.neu(), name, art);
    }

    public Person umbenennen(String neuerName) {
        return new Person(id, neuerName, art);
    }

    public boolean istHaushalt() {
        return art == PersonArt.HAUSHALT;
    }
}
