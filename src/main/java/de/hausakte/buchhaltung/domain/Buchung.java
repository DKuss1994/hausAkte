package de.hausakte.buchhaltung.domain;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Eine Zeile im EÜR-Journal. Gebucht wird nach Zufluss/Abfluss (§ 11 EStG): Einnahmen am Tag der Zahlung,
 * Ausgaben am Tag der Bezahlung. Unveränderbar – eine Storno-Buchung hebt sie mit umgekehrtem Vorzeichen auf.
 */
public record Buchung(UUID id, LocalDate datum, Kategorie kategorie, long cent, String beschreibung, UUID belegId, UUID rechnungId,
                      UUID stornoZu, UUID personId, String erstelltVon) {

    public Buchung {
        if (cent == 0) throw new IllegalArgumentException("Betrag darf nicht 0 sein.");
        if (beschreibung == null || beschreibung.isBlank()) throw new IllegalArgumentException("Bitte eine Beschreibung angeben.");
    }

    /** Vorzeichenbehaftet für den Gewinn: Einnahmen positiv, Ausgaben negativ. */
    public long gewinnwirkung() {
        return kategorie.einnahme ? cent : -cent;
    }

    public Buchung storno(UUID neueId, LocalDate datum, String von) {
        return new Buchung(neueId, datum, kategorie, -cent, "Storno: " + beschreibung, belegId, rechnungId, id, personId, von);
    }
}
