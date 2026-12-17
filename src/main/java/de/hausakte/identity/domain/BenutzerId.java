package de.hausakte.identity.domain;

import java.util.Objects;
import java.util.UUID;

public record BenutzerId(UUID wert) {
    public BenutzerId {
        Objects.requireNonNull(wert);
    }

    public static BenutzerId neu() {
        return new BenutzerId(UUID.randomUUID());
    }
}
