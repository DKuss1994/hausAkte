package de.hausakte.archive;

import java.util.Objects;
import java.util.UUID;

public record DokumentId(UUID wert) {
    public DokumentId {
        Objects.requireNonNull(wert);
    }

    public static DokumentId neu() {
        return new DokumentId(UUID.randomUUID());
    }

    public static DokumentId aus(String text) {
        return new DokumentId(UUID.fromString(text));
    }

    @Override
    public String toString() {
        return wert.toString();
    }
}
