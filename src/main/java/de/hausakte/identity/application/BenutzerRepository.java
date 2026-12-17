package de.hausakte.identity.application;

import de.hausakte.identity.domain.Benutzer;
import de.hausakte.identity.domain.Login;

import java.util.List;
import java.util.Optional;

public interface BenutzerRepository {
    void speichern(Benutzer benutzer);

    Optional<Benutzer> findeNachLogin(Login login);

    List<Benutzer> alle();

    long anzahl();
}
