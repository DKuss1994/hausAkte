package de.hausakte.archive.domain;

/** Fachlicher Fehler beim Arbeiten mit Ordnern; die Meldung kann direkt angezeigt werden. */
public class OrdnerFehler extends RuntimeException {
    public OrdnerFehler(String meldung) {
        super(meldung);
    }
}
