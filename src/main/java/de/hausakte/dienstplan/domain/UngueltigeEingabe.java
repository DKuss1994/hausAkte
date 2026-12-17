package de.hausakte.dienstplan.domain;

public class UngueltigeEingabe extends RuntimeException {
    public UngueltigeEingabe(String meldung) {
        super(meldung);
    }
}
