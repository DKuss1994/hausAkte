package de.hausakte.archive.domain;

import java.time.LocalDate;

/** Zu welchem Steuerjahr gehört ein Dokument? Ein im Text genanntes Jahr („für 2025“) zählt, wenn es plausibel ist. */
public final class Steuerjahr {

    private Steuerjahr() {
    }

    public static int bestimme(LocalDate datum, Integer jahrImText) {
        if (jahrImText != null && jahrImText <= datum.getYear() && jahrImText >= datum.getYear() - 2) return jahrImText;
        return datum.getYear();
    }
}
