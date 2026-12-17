package de.hausakte.classification.domain;

import java.util.List;

/** Kandidaten nach Punkten sortiert (bester zuerst) und die Sicherheit für den besten. */
public record ArtErgebnis(List<ArtKandidat> kandidaten, Konfidenz konfidenz) {
    public ArtKandidat beste() {
        return kandidaten.getFirst();
    }
}
