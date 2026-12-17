package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;

import java.util.List;
import java.util.Set;

/**
 * Ergebnis der Erkennung.
 *
 * @param hauptperson die Person, in deren Ordner abgelegt wird ({@code null} = unbekannt)
 * @param frage       nur bei Stufe KLAEREN
 */
public record Entscheidung(Konfidenz.Stufe stufe, String art, PersonId hauptperson, Set<PersonId> personen, Konfidenz konfidenz,
                           String frage, List<Vorschlag> vorschlaege, List<String> gruende) {
}
