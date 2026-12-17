package de.hausakte.dienstplan.domain;

import de.hausakte.processing.Bereich;

/** Wo eine Zeile und ihre Zellen auf dem Seitenbild liegen (zum Anzeigen und Nachlesen); Felder dürfen fehlen. */
public record Zellen(int seite, Bereich zeile, Bereich zeit, Bereich stunden) {
}
