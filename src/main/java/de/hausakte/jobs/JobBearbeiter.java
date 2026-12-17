package de.hausakte.jobs;

import java.util.UUID;

/** Wird von Modulen implementiert, die einen Schritt (z. B. "OCR") ausführen. */
public interface JobBearbeiter {

    String schritt();

    void bearbeite(UUID dokument) throws Exception;

    /** Nach dem letzten erfolglosen Versuch. */
    void endgueltigFehlgeschlagen(UUID dokument, String grund);
}
