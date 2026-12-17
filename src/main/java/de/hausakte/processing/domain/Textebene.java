package de.hausakte.processing.domain;

import java.util.List;

/** Entscheidet, ob ein PDF echten Text enthält (z. B. digitale Rechnung) oder ein Scan ist. */
public final class Textebene {

    static final int MIN_ZEICHEN_JE_SEITE = 20;

    private Textebene() {
    }

    public static boolean reicht(List<String> textJeSeite) {
        return !textJeSeite.isEmpty() && textJeSeite.stream()
                .allMatch(t -> t.replaceAll("\\s", "").length() >= MIN_ZEICHEN_JE_SEITE);
    }
}
