package de.hausakte.gehalt.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/** Ein Dienst aus dem Dienstplan; {@code stundenMin} = bezahlte Minuten (ohne Pause). */
public record Schichtdaten(LocalDate datum, String dienst, LocalTime beginn, LocalTime ende, int stundenMin) {
}
