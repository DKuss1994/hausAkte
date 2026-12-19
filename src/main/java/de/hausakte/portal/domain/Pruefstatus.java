package de.hausakte.portal.domain;

import java.time.Instant;

/** Ergebnis von ./sichern.sh --pruefen (restic check) bzw. --probe (Probe-Wiederherstellung). */
public record Pruefstatus(Instant zeit, boolean erfolg, String meldung) {
}
