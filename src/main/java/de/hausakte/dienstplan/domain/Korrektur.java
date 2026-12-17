package de.hausakte.dienstplan.domain;

/** Eingaben aus der Prüfansicht (Texte, wie getippt). Leere Zeiten = ganztägiger Eintrag; {@code null} = unverändert. */
public record Korrektur(String dienst, String beginn, String ende, String stunden, String bemerkung) {
}
