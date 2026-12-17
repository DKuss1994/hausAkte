package de.hausakte.portal.domain;

import java.time.Instant;

/** Inhalt der Statusdatei, die ./sichern.sh nach jedem Lauf schreibt. */
public record Sicherungsstatus(Instant zeit, boolean erfolg, String meldung, boolean lokal, String ziel, Long freiGb) {

    public Sicherungsstatus(Instant zeit, boolean erfolg, String meldung, boolean lokal) {
        this(zeit, erfolg, meldung, lokal, null, null);
    }
}
