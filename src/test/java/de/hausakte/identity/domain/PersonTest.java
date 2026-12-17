package de.hausakte.identity.domain;

import de.hausakte.identity.PersonId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PersonTest {

    @Test
    void name_wird_bereinigt() {
        var person = Person.neu("  Mia   Mustermann ", PersonArt.MENSCH);
        assertThat(person.name()).isEqualTo("Mia Mustermann");
        assertThat(person.id()).isNotNull();
    }

    @Test
    void name_darf_nicht_leer_sein() {
        assertThatThrownBy(() -> Person.neu("  ", PersonArt.MENSCH))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessage("Bitte einen Namen angeben.");
    }

    @Test
    void haushalt_ist_eine_besondere_person() {
        assertThat(Person.neu("Haushalt", PersonArt.HAUSHALT).istHaushalt()).isTrue();
        assertThat(Person.neu("Emil Mustermann", PersonArt.MENSCH).istHaushalt()).isFalse();
    }

    @Test
    void umbenennen_behaelt_die_id() {
        var person = new Person(PersonId.neu(), "Emil", PersonArt.MENSCH);
        var umbenannt = person.umbenennen("Emil Mustermann");
        assertThat(umbenannt.id()).isEqualTo(person.id());
        assertThat(umbenannt.name()).isEqualTo("Emil Mustermann");
    }
}
