package de.hausakte.identity;

/** Öffentliche Sicht auf eine Person für andere Module. */
public record PersonAnsicht(PersonId id, String name, boolean haushalt) {
}
