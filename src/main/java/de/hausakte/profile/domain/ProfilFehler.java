package de.hausakte.profile.domain;

public class ProfilFehler extends RuntimeException {
    public ProfilFehler(String meldung) {
        super(meldung);
    }
}
