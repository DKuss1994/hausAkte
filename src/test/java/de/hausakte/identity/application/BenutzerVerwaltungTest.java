package de.hausakte.identity.application;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.domain.IdentitaetsFehler;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Rolle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BenutzerVerwaltungTest {

    final IdentitaetFakes.Personen personen = new IdentitaetFakes.Personen();
    final IdentitaetFakes.BenutzerListe benutzer = new IdentitaetFakes.BenutzerListe();
    final BenutzerVerwaltung verwaltung = new BenutzerVerwaltung(benutzer, personen, new IdentitaetFakes.Kodierer());
    final PersonenVerwaltung personenVerwaltung = new PersonenVerwaltung(personen);
    PersonId daniel;
    PersonId mia;

    @BeforeEach
    void vorbereiten() {
        daniel = personenVerwaltung.anlegen("Daniel Mustermann");
        mia = personenVerwaltung.anlegen("Mia Mustermann");
        verwaltung.anlegenOhnePruefung("daniel", "admin-passwort-1", Rolle.ADMIN, daniel);
    }

    @Test
    void admin_legt_benutzer_fuer_mia_an() {
        verwaltung.anlegen(new Login("daniel"), "mia", "mias-passwort", Rolle.MITGLIED, mia);

        var angelegt = benutzer.findeNachLogin(new Login("mia")).orElseThrow();
        assertThat(angelegt.rolle()).isEqualTo(Rolle.MITGLIED);
        assertThat(angelegt.person()).isEqualTo(mia);
        assertThat(angelegt.passwortHash()).isNotEqualTo("mias-passwort").startsWith("{test}");
    }

    @Test
    void mitglied_darf_keine_benutzer_anlegen() {
        verwaltung.anlegen(new Login("daniel"), "mia", "mias-passwort", Rolle.MITGLIED, mia);

        assertThatThrownBy(() -> verwaltung.anlegen(new Login("mia"), "emil", "eriks-passwort", Rolle.MITGLIED, mia))
                .isInstanceOf(KeineBerechtigung.class);
    }

    @Test
    void benutzername_darf_es_nur_einmal_geben() {
        assertThatThrownBy(() -> verwaltung.anlegen(new Login("daniel"), "Daniel", "noch-ein-passwort", Rolle.MITGLIED, daniel))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessage("Den Benutzernamen „daniel“ gibt es schon.");
    }

    @Test
    void person_muss_existieren() {
        assertThatThrownBy(() -> verwaltung.anlegen(new Login("daniel"), "gast", "gast-passwort-1", Rolle.MITGLIED, PersonId.neu()))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessage("Diese Person gibt es nicht.");
    }

    @Test
    void zu_kurzes_passwort_wird_abgelehnt() {
        assertThatThrownBy(() -> verwaltung.anlegen(new Login("daniel"), "mia", "kurz", Rolle.MITGLIED, mia))
                .isInstanceOf(IdentitaetsFehler.class);
        assertThat(benutzer.findeNachLogin(new Login("mia"))).isEmpty();
    }
}
