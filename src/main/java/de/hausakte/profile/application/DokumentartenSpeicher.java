package de.hausakte.profile.application;

import java.util.Optional;

public interface DokumentartenSpeicher {
    Optional<String> laden();

    void speichern(String yaml);
}
