package de.hausakte.classification.application;

import de.hausakte.profile.Dokumentart;

import java.util.List;
import java.util.Optional;

/** Port: lokales Sprachmodell (Ollama) als dritte Stufe der Erkennung. */
@FunctionalInterface
public interface Sprachmodell {

    record Vorschlag(String art, double sicherheit, String begruendung) {
    }

    class NichtErreichbar extends RuntimeException {
        public NichtErreichbar(String meldung) {
            super(meldung);
        }
    }

    /** @throws NichtErreichbar wenn Ollama nicht läuft – die Erkennung arbeitet dann ohne Sprachmodell weiter */
    Optional<Vorschlag> einordnen(String text, List<Dokumentart> arten, List<Lernbeispiel> beispiele);
}
