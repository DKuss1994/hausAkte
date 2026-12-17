package de.hausakte.archive.domain;

import de.hausakte.archive.OrdnerId;

/** Dokumentart (Schlüssel eines Profils), Ordner und ob das Papier weg kann (z. B. Werbung). */
public record Einordnung(String art, OrdnerId ordner, boolean kannWeg) {
    public static final Einordnung OFFEN = new Einordnung(null, null, false);
}
