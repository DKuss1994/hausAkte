package de.hausakte.dienstplan.application;

import de.hausakte.identity.PersonAnsicht;

import java.util.List;

@FunctionalInterface
public interface PersonenListe {
    List<PersonAnsicht> alle();
}
