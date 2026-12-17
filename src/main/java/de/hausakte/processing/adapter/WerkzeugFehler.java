package de.hausakte.processing.adapter;

public class WerkzeugFehler extends RuntimeException {
    public WerkzeugFehler(String meldung) {
        super(meldung);
    }
}
