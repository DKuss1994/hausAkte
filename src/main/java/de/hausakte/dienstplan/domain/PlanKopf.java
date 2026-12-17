package de.hausakte.dienstplan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Angaben aus Kopf und Fußzeile; jedes Feld kann fehlen ({@code null}), wenn es nicht lesbar war. */
public record PlanKopf(String name, String planNr, LocalDate von, LocalDate bis, boolean vorlaeufig,
                       Integer gesamtzeitMinuten, BigDecimal industrie, Integer arbeitstage, LocalDate erstelltAm) {
}
