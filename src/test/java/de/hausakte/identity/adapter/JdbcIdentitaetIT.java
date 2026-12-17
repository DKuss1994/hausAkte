package de.hausakte.identity.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.identity.Personen;
import de.hausakte.identity.application.BenutzerRepository;
import de.hausakte.identity.application.PersonRepository;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Person;
import de.hausakte.identity.domain.PersonArt;
import de.hausakte.identity.domain.Rolle;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcIdentitaetIT extends IntegrationsTest {

    @Autowired PersonRepository personenRepo;
    @Autowired BenutzerRepository benutzerRepo;
    @Autowired Personen personen;

    @Test
    void erst_einrichtung_hat_admin_familie_und_haushalt_angelegt() {
        var admin = benutzerRepo.findeNachLogin(new Login("daniel")).orElseThrow();
        assertThat(admin.rolle()).isEqualTo(Rolle.ADMIN);
        assertThat(admin.passwortHash()).startsWith("{bcrypt}").doesNotContain(ADMIN_PASSWORT);
        assertThat(personen.alle()).extracting("name")
                .contains("Daniel Test", "Mia Test", "Emil Test")
                .last().isEqualTo("Haushalt");
    }

    @Test
    void person_speichern_aendern_und_nach_name_finden() {
        var person = Person.neu("Oma Test", PersonArt.MENSCH);
        personenRepo.speichern(person);
        personenRepo.speichern(person.umbenennen("Oma Erna"));

        assertThat(personenRepo.finde(person.id())).hasValueSatisfying(p -> assertThat(p.name()).isEqualTo("Oma Erna"));
        assertThat(personenRepo.findeNachName("oma erna")).isPresent();
    }
}
