package de.hausakte.identity.application;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.domain.Benutzer;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Person;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Fakes für die Ports des Identitätsmoduls. */
class IdentitaetFakes {

    static class Personen implements PersonRepository {
        final Map<PersonId, Person> daten = new LinkedHashMap<>();

        @Override public void speichern(Person person) { daten.put(person.id(), person); }
        @Override public Optional<Person> finde(PersonId id) { return Optional.ofNullable(daten.get(id)); }
        @Override public List<Person> alle() { return new ArrayList<>(daten.values()); }
        @Override public Optional<Person> findeNachName(String name) {
            return daten.values().stream().filter(p -> p.name().equalsIgnoreCase(name)).findFirst();
        }
    }

    static class BenutzerListe implements BenutzerRepository {
        final Map<String, Benutzer> daten = new LinkedHashMap<>();

        @Override public void speichern(Benutzer benutzer) { daten.put(benutzer.login().wert(), benutzer); }
        @Override public Optional<Benutzer> findeNachLogin(Login login) { return Optional.ofNullable(daten.get(login.wert())); }
        @Override public List<Benutzer> alle() { return new ArrayList<>(daten.values()); }
        @Override public long anzahl() { return daten.size(); }
    }

    /** Kodiert sichtbar, damit Tests prüfen können, dass nie Klartext gespeichert wird. */
    static class Kodierer implements PasswortKodierer {
        @Override public String kodiere(String klartext) { return "{test}" + new StringBuilder(klartext).reverse(); }
    }
}
