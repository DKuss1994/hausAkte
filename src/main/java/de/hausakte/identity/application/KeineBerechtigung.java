package de.hausakte.identity.application;

import de.hausakte.identity.domain.IdentitaetsFehler;

public class KeineBerechtigung extends IdentitaetsFehler {
    public KeineBerechtigung() {
        super("Nur Admins dürfen Benutzer verwalten.");
    }
}
