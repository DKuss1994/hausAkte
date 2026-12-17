package de.hausakte.archive.application;

import java.util.List;
import java.util.UUID;

public interface GespeicherteSuchen {

    record Gespeichert(UUID id, String name, String abfrage) {
    }

    /** Legt an oder ersetzt eine Suche gleichen Namens. */
    void speichern(String name, String abfrage);

    void loeschen(UUID id);

    List<Gespeichert> alle();
}
