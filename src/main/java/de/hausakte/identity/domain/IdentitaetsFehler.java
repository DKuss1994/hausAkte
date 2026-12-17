package de.hausakte.identity.domain;

/** Fachlicher Fehler mit einer Meldung, die so in der Oberfläche angezeigt werden kann. */
public class IdentitaetsFehler extends RuntimeException {
    public IdentitaetsFehler(String meldung) {
        super(meldung);
    }
}
