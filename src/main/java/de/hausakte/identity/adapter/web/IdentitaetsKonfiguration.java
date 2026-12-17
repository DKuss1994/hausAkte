package de.hausakte.identity.adapter.web;

import de.hausakte.identity.application.BenutzerRepository;
import de.hausakte.identity.application.BenutzerVerwaltung;
import de.hausakte.identity.application.ErstEinrichtung;
import de.hausakte.identity.application.PersonRepository;
import de.hausakte.identity.application.PersonenVerwaltung;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Arrays;
import java.util.List;

/** Verdrahtet die frameworkfreien Anwendungsdienste des Moduls identity. */
@Configuration
@EnableConfigurationProperties(IdentitaetsKonfiguration.ErstEinrichtungEigenschaften.class)
class IdentitaetsKonfiguration {

    @ConfigurationProperties("hausakte.erst-einrichtung")
    record ErstEinrichtungEigenschaften(String adminLogin, String adminPasswort, String adminName,
                                        String weiterePersonen) {
        List<String> personenListe() {
            return weiterePersonen == null ? List.of()
                    : Arrays.stream(weiterePersonen.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
        }
    }

    @Bean
    PersonenVerwaltung personenVerwaltung(PersonRepository personen) {
        return new PersonenVerwaltung(personen);
    }

    @Bean
    BenutzerVerwaltung benutzerVerwaltung(BenutzerRepository benutzer, PersonRepository personen, PasswordEncoder kodierer) {
        return new BenutzerVerwaltung(benutzer, personen, kodierer::encode);
    }

    @Bean
    ApplicationRunner erstEinrichtung(BenutzerRepository benutzer, PersonenVerwaltung personen,
                                      BenutzerVerwaltung benutzerVerwaltung, ErstEinrichtungEigenschaften e) {
        var einrichtung = new ErstEinrichtung(benutzer, personen, benutzerVerwaltung);
        // läuft vor allen anderen Start-Aufgaben (z. B. der Ordner-Grundstruktur, die die Personen braucht)
        return new GeordneterStart(() -> einrichtung.ausfuehren(new ErstEinrichtung.Vorgaben(
                e.adminLogin(), e.adminPasswort(), e.adminName(), e.personenListe())));
    }

    record GeordneterStart(Runnable arbeit) implements ApplicationRunner, org.springframework.core.Ordered {
        @Override
        public void run(org.springframework.boot.ApplicationArguments args) {
            arbeit.run();
        }

        @Override
        public int getOrder() {
            return HIGHEST_PRECEDENCE;
        }
    }
}
