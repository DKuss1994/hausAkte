package de.hausakte.identity.application;

import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.identity.domain.IdentitaetsFehler;
import de.hausakte.identity.domain.Person;
import de.hausakte.identity.domain.PersonArt;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class PersonenVerwaltung implements Personen {

    static final String HAUSHALT = "Haushalt";

    private final PersonRepository repository;
    private final Comparator<PersonAnsicht> reihenfolge;

    public PersonenVerwaltung(PersonRepository repository) {
        this.repository = repository;
        Collator deutsch = Collator.getInstance(Locale.GERMANY);
        this.reihenfolge = Comparator.comparing(PersonAnsicht::haushalt)
                .thenComparing(PersonAnsicht::name, deutsch);
    }

    public PersonId anlegen(String name) {
        return speichereNeu(Person.neu(name, PersonArt.MENSCH));
    }

    public PersonId anlegenHaushalt() {
        return speichereNeu(Person.neu(HAUSHALT, PersonArt.HAUSHALT));
    }

    public void umbenennen(PersonId id, String neuerName) {
        Person person = repository.finde(id).orElseThrow(() -> new IdentitaetsFehler("Diese Person gibt es nicht."));
        Person umbenannt = person.umbenennen(neuerName);
        repository.findeNachName(umbenannt.name())
                .filter(andere -> !andere.id().equals(id))
                .ifPresent(andere -> {
                    throw schonVorhanden(umbenannt.name());
                });
        repository.speichern(umbenannt);
    }

    @Override
    public List<PersonAnsicht> alle() {
        return repository.alle().stream().map(PersonenVerwaltung::ansicht).sorted(reihenfolge).toList();
    }

    @Override
    public Optional<PersonAnsicht> finde(PersonId id) {
        return repository.finde(id).map(PersonenVerwaltung::ansicht);
    }

    @Override
    public boolean existiert(PersonId id) {
        return repository.finde(id).isPresent();
    }

    Optional<Person> findeNachName(String name) {
        return repository.findeNachName(name.strip().replaceAll("\\s+", " "));
    }

    private PersonId speichereNeu(Person person) {
        if (repository.findeNachName(person.name()).isPresent()) {
            throw schonVorhanden(person.name());
        }
        repository.speichern(person);
        return person.id();
    }

    private static IdentitaetsFehler schonVorhanden(String name) {
        return new IdentitaetsFehler("Die Person „" + name + "“ gibt es schon.");
    }

    private static PersonAnsicht ansicht(Person person) {
        return new PersonAnsicht(person.id(), person.name(), person.istHaushalt());
    }
}
