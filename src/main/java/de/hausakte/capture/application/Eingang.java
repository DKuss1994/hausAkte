package de.hausakte.capture.application;

import de.hausakte.identity.PersonId;

import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;

/**
 * Eine hochgeladene Datei.
 *
 * @param person    optional vorbelegte Person, sonst erkennt die App sie später
 * @param erzwingen auch speichern, wenn es eine Dublette ist
 * @param benutzer  Login des Hochladenden
 * @param stapel    Fotos, die in einem Rutsch hochgeladen wurden ({@code null} = einzeln)
 * @param position  Reihenfolge im Stapel (Aufnahmezeit)
 */
public record Eingang(String dateiname, InputStream inhalt, Optional<PersonId> person, boolean erzwingen,
                      String benutzer, UUID stapel, int position) {

    public Eingang(String dateiname, InputStream inhalt, Optional<PersonId> person, boolean erzwingen, String benutzer) {
        this(dateiname, inhalt, person, erzwingen, benutzer, null, 0);
    }
}
