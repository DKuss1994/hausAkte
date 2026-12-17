package de.hausakte.dienstplan;

import java.time.LocalDate;
import java.time.LocalTime;

/** Öffentliche Sicht auf einen geplanten Dienst (nur Dienste mit Arbeitszeit). */
public record GeplanterDienst(LocalDate datum, String dienst, LocalTime beginn, LocalTime ende, int stundenMin) {
}
