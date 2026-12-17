package de.hausakte.identity.application;

import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Rolle;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErstEinrichtungTest {

    final IdentitaetFakes.Personen personen = new IdentitaetFakes.Personen();
    final IdentitaetFakes.BenutzerListe benutzer = new IdentitaetFakes.BenutzerListe();
    final PersonenVerwaltung personenVerwaltung = new PersonenVerwaltung(personen);
    final BenutzerVerwaltung benutzerVerwaltung = new BenutzerVerwaltung(benutzer, personen, new IdentitaetFakes.Kodierer());
    final ErstEinrichtung einrichtung = new ErstEinrichtung(benutzer, personenVerwaltung, benutzerVerwaltung);

    @Test
    void erster_start_legt_admin_haushalt_und_familie_an() {
        einrichtung.ausfuehren(new ErstEinrichtung.Vorgaben("daniel", "start-passwort-1", "Daniel Mustermann",
                List.of("Mia Mustermann", " Emil Mustermann ")));

        var admin = benutzer.findeNachLogin(new Login("daniel")).orElseThrow();
        assertThat(admin.rolle()).isEqualTo(Rolle.ADMIN);
        assertThat(personen.finde(admin.person())).hasValueSatisfying(p -> assertThat(p.name()).isEqualTo("Daniel Mustermann"));
        assertThat(personenVerwaltung.alle()).extracting("name")
                .containsExactly("Daniel Mustermann", "Emil Mustermann", "Mia Mustermann", "Haushalt");
    }

    @Test
    void spaetere_starts_aendern_nichts() {
        einrichtung.ausfuehren(new ErstEinrichtung.Vorgaben("daniel", "start-passwort-1", "Daniel Mustermann", List.of()));
        einrichtung.ausfuehren(new ErstEinrichtung.Vorgaben("anderer", "", "Jemand", List.of("Noch wer")));

        assertThat(benutzer.anzahl()).isEqualTo(1);
        assertThat(personenVerwaltung.alle()).hasSize(2);
    }

    @Test
    void ohne_passwort_gibt_es_beim_ersten_start_eine_klare_meldung() {
        assertThatThrownBy(() -> einrichtung.ausfuehren(new ErstEinrichtung.Vorgaben("daniel", " ", "Daniel", List.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HAUSAKTE_ADMIN_PASSWORT");
    }
}
