package de.hausakte.identity;

import java.util.Objects;
import java.util.UUID;

public record PersonId(UUID wert) {
    public PersonId {
        Objects.requireNonNull(wert);
    }

    public static PersonId neu() {
        return new PersonId(UUID.randomUUID());
    }

    public static PersonId aus(String text) {
        return new PersonId(UUID.fromString(text));
    }

    @Override
    public String toString() {
        return wert.toString();
    }
}
