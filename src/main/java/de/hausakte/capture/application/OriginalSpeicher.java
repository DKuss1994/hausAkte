package de.hausakte.capture.application;

import de.hausakte.capture.domain.Speicherpfad;

import java.io.InputStream;

/** Port für das Speichern von Originaldateien. */
public interface OriginalSpeicher {

    /** Liest den Datenstrom vollständig in eine temporäre Datei; bricht bei mehr als {@code maxBytes} ab. */
    Zwischenablage zwischenspeichern(InputStream inhalt, long maxBytes);

    InputStream oeffnen(Zwischenablage zwischenablage);

    /** Verschiebt die Datei atomar an ihren endgültigen Ort. */
    void uebernehmen(Zwischenablage zwischenablage, Speicherpfad ziel);

    void verwerfen(Zwischenablage zwischenablage);

    void loeschen(Speicherpfad pfad);
}
