package de.hausakte.capture.application;

import de.hausakte.identity.PersonId;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * Fotos, die mit der Kamera-Seite nacheinander aufgenommen wurden: Sie gehören sicher zusammen und werden
 * ein Dokument mit mehreren Seiten (ohne Stapelprüfung).
 */
public record Aufnahme(List<Seite> seiten, Optional<PersonId> person, boolean erzwingen, String benutzer) {

    public record Seite(String dateiname, InputStream inhalt) {
    }

    public Aufnahme {
        seiten = List.copyOf(seiten);
    }
}
