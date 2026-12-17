package de.hausakte.archive;

import java.util.Objects;
import java.util.UUID;

public record OrdnerId(UUID wert) {
    public OrdnerId {
        Objects.requireNonNull(wert);
    }

    public static OrdnerId neu() {
        return new OrdnerId(UUID.randomUUID());
    }

    public static OrdnerId aus(String text) {
        return new OrdnerId(UUID.fromString(text));
    }

    @Override
    public String toString() {
        return wert.toString();
    }
}
