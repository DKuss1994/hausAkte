package de.hausakte.classification.domain;

import java.util.List;

public record PersonErgebnis(List<PersonKandidat> kandidaten, Konfidenz konfidenz) {
    /** Beste Vermutung oder {@code null}, wenn keine Person vorkommt. */
    public PersonKandidat beste() {
        return kandidaten.isEmpty() ? null : kandidaten.getFirst();
    }
}
