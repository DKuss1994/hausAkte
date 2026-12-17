package de.hausakte.identity.application;

import de.hausakte.identity.domain.IdentitaetsFehler;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PersonenVerwaltungTest {

    final IdentitaetFakes.Personen repo = new IdentitaetFakes.Personen();
    final PersonenVerwaltung verwaltung = new PersonenVerwaltung(repo);

    @Test
    void person_anlegen_und_auflisten() {
        var id = verwaltung.anlegen("Emil Mustermann");
        assertThat(verwaltung.alle()).extracting("name").containsExactly("Emil Mustermann");
        assertThat(verwaltung.existiert(id)).isTrue();
    }

    @Test
    void doppelte_namen_werden_abgelehnt() {
        verwaltung.anlegen("Emil Mustermann");
        assertThatThrownBy(() -> verwaltung.anlegen("emil mustermann"))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessage("Die Person „emil mustermann“ gibt es schon.");
    }

    @Test
    void person_umbenennen() {
        var id = verwaltung.anlegen("Emil");
        verwaltung.umbenennen(id, "Emil Mustermann");
        assertThat(verwaltung.finde(id)).hasValueSatisfying(p -> assertThat(p.name()).isEqualTo("Emil Mustermann"));
    }

    @Test
    void haushalt_steht_am_ende_der_liste() {
        verwaltung.anlegenHaushalt();
        verwaltung.anlegen("Mia Mustermann");
        verwaltung.anlegen("Daniel Mustermann");
        assertThat(verwaltung.alle()).extracting("name").containsExactly("Daniel Mustermann", "Mia Mustermann", "Haushalt");
        assertThat(verwaltung.alle().get(2).haushalt()).isTrue();
    }
}
