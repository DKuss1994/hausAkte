package de.hausakte.archive.domain;

import de.hausakte.archive.OrdnerId;
import de.hausakte.identity.PersonId;

/**
 * Ein Ordner. {@code person} ist nur bei Personenordnern gesetzt (oberste Ebene, z. B. „Daniel Mustermann“) – so bleibt die
 * Zuordnung erhalten, auch wenn die Person oder der Ordner umbenannt wird.
 */
public record Ordner(OrdnerId id, OrdnerId elternteil, String name, PersonId person) {
}
