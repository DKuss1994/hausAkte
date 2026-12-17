package de.hausakte.identity.application;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.domain.Person;
import de.hausakte.identity.domain.Rolle;

import java.util.List;

/** Beim allerersten Start: Admin-Konto, seine Person, weitere Personen und „Haushalt“ anlegen. */
public class ErstEinrichtung {

    public record Vorgaben(String adminLogin, String adminPasswort, String adminName, List<String> weiterePersonen) {
    }

    private final BenutzerRepository benutzer;
    private final PersonenVerwaltung personen;
    private final BenutzerVerwaltung benutzerVerwaltung;

    public ErstEinrichtung(BenutzerRepository benutzer, PersonenVerwaltung personen, BenutzerVerwaltung benutzerVerwaltung) {
        this.benutzer = benutzer;
        this.personen = personen;
        this.benutzerVerwaltung = benutzerVerwaltung;
    }

    public void ausfuehren(Vorgaben vorgaben) {
        if (benutzer.anzahl() > 0) {
            return;
        }
        if (vorgaben.adminPasswort() == null || vorgaben.adminPasswort().isBlank()) {
            throw new IllegalStateException("Erster Start ohne Admin-Passwort. Bitte HAUSAKTE_ADMIN_PASSWORT in der "
                    + ".env eintragen und neu starten.");
        }
        String adminName = vorgaben.adminName() == null || vorgaben.adminName().isBlank() ? "Admin" : vorgaben.adminName();
        PersonId admin = findeOderLegeAn(adminName);
        vorgaben.weiterePersonen().stream().filter(name -> !name.isBlank()).forEach(this::findeOderLegeAn);
        if (personen.findeNachName(PersonenVerwaltung.HAUSHALT).isEmpty()) {
            personen.anlegenHaushalt();
        }
        benutzerVerwaltung.anlegenOhnePruefung(vorgaben.adminLogin(), vorgaben.adminPasswort(), Rolle.ADMIN, admin);
    }

    private PersonId findeOderLegeAn(String name) {
        return personen.findeNachName(name).map(Person::id).orElseGet(() -> personen.anlegen(name));
    }
}
