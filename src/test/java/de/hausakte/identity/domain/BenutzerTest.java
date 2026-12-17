package de.hausakte.identity.domain;

import de.hausakte.identity.PersonId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BenutzerTest {

    @Test
    void login_wird_kleingeschrieben_und_bereinigt() {
        assertThat(new Login("  Mia ").wert()).isEqualTo("mia");
    }

    @Test
    void login_erlaubt_nur_einfache_zeichen() {
        assertThatThrownBy(() -> new Login("me lina"))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessageContaining("Benutzername");
        assertThatThrownBy(() -> new Login("m")).isInstanceOf(IdentitaetsFehler.class);
    }

    @Test
    void passwort_braucht_mindestens_zehn_zeichen() {
        assertThatThrownBy(() -> Passwortregel.pruefe("kurz"))
                .isInstanceOf(IdentitaetsFehler.class)
                .hasMessage("Das Passwort braucht mindestens 10 Zeichen.");
        Passwortregel.pruefe("lang-genug-123");
    }

    @Test
    void nur_admin_darf_benutzer_verwalten() {
        var admin = new Benutzer(BenutzerId.neu(), new Login("daniel"), "{bcrypt}x", Rolle.ADMIN, PersonId.neu());
        var mitglied = new Benutzer(BenutzerId.neu(), new Login("mia"), "{bcrypt}x", Rolle.MITGLIED, PersonId.neu());
        assertThat(admin.darfBenutzerVerwalten()).isTrue();
        assertThat(mitglied.darfBenutzerVerwalten()).isFalse();
    }

    @Test
    void rolle_hat_deutschen_anzeigenamen() {
        assertThat(Rolle.ADMIN.anzeige()).isEqualTo("Admin");
        assertThat(Rolle.MITGLIED.anzeige()).isEqualTo("Mitglied");
    }
}
