package de.hausakte.identity.application;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.domain.Benutzer;
import de.hausakte.identity.domain.BenutzerId;
import de.hausakte.identity.domain.IdentitaetsFehler;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Passwortregel;
import de.hausakte.identity.domain.Rolle;

import java.util.Comparator;
import java.util.List;

public class BenutzerVerwaltung {

    private final BenutzerRepository benutzer;
    private final PersonRepository personen;
    private final PasswortKodierer kodierer;

    public BenutzerVerwaltung(BenutzerRepository benutzer, PersonRepository personen, PasswortKodierer kodierer) {
        this.benutzer = benutzer;
        this.personen = personen;
        this.kodierer = kodierer;
    }

    /** Legt einen Benutzer an, sofern der Ausführende Admin ist. */
    public void anlegen(Login ausfuehrender, String login, String passwort, Rolle rolle, PersonId person) {
        boolean darf = benutzer.findeNachLogin(ausfuehrender).map(Benutzer::darfBenutzerVerwalten).orElse(false);
        if (!darf) {
            throw new KeineBerechtigung();
        }
        anlegenOhnePruefung(login, passwort, rolle, person);
    }

    /** Nur für die Erst-Einrichtung: ohne Rechteprüfung. */
    public void anlegenOhnePruefung(String login, String passwort, Rolle rolle, PersonId person) {
        Login neuerLogin = new Login(login);
        if (benutzer.findeNachLogin(neuerLogin).isPresent()) {
            throw new IdentitaetsFehler("Den Benutzernamen „" + neuerLogin.wert() + "“ gibt es schon.");
        }
        if (person == null || personen.finde(person).isEmpty()) {
            throw new IdentitaetsFehler("Diese Person gibt es nicht.");
        }
        Passwortregel.pruefe(passwort);
        benutzer.speichern(new Benutzer(BenutzerId.neu(), neuerLogin, kodierer.kodiere(passwort), rolle, person));
    }

    public List<Benutzer> alle() {
        return benutzer.alle().stream().sorted(Comparator.comparing(b -> b.login().wert())).toList();
    }
}
