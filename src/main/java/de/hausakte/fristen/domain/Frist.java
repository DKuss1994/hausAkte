package de.hausakte.fristen.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/** Eine erkannte Frist; {@code unsicher} z. B. bei „innerhalb eines Monats“ (umgerechnet ab Eingang). */
public record Frist(LocalDate datum, LocalTime uhrzeit, Fristart art, String beschreibung, boolean unsicher) {

    public enum Dringlichkeit { UEBERFAELLIG, BALD, SPAETER }

    static final int BALD_TAGE = 14;

    public static Dringlichkeit dringlichkeit(LocalDate datum, LocalDate heute) {
        if (datum.isBefore(heute)) return Dringlichkeit.UEBERFAELLIG;
        return !datum.isAfter(heute.plusDays(BALD_TAGE)) ? Dringlichkeit.BALD : Dringlichkeit.SPAETER;
    }
}
