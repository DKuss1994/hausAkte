package de.hausakte.identity.domain;

import de.hausakte.identity.PersonId;

import java.util.Objects;

/** Ein Login-Konto. Das Passwort liegt nur als Hash vor. */
public record Benutzer(BenutzerId id, Login login, String passwortHash, Rolle rolle, PersonId person) {

    public Benutzer {
        Objects.requireNonNull(id);
        Objects.requireNonNull(login);
        Objects.requireNonNull(passwortHash);
        Objects.requireNonNull(rolle);
    }

    public boolean darfBenutzerVerwalten() {
        return rolle == Rolle.ADMIN;
    }
}
