package de.hausakte.identity.adapter.web;

import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.application.BenutzerVerwaltung;
import de.hausakte.identity.application.PersonenVerwaltung;
import de.hausakte.identity.domain.IdentitaetsFehler;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Rolle;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.Map;
import java.util.stream.Collectors;

/** Benutzerverwaltung – nur für Admins (siehe SicherheitsKonfiguration). */
@Controller
class BenutzerController {

    record BenutzerZeile(String login, String rolle, String person) {
    }

    private final BenutzerVerwaltung benutzer;
    private final PersonenVerwaltung personen;

    BenutzerController(BenutzerVerwaltung benutzer, PersonenVerwaltung personen) {
        this.benutzer = benutzer;
        this.personen = personen;
    }

    @GetMapping("/benutzer")
    String liste(Model model) {
        Map<PersonId, String> namen = personen.alle().stream()
                .collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
        model.addAttribute("benutzer", benutzer.alle().stream()
                .map(b -> new BenutzerZeile(b.login().wert(), b.rolle().anzeige(),
                        b.person() == null ? "–" : namen.getOrDefault(b.person(), "–")))
                .toList());
        model.addAttribute("personen", personen.alle());
        model.addAttribute("rollen", Rolle.values());
        return "benutzer";
    }

    @PostMapping("/benutzer")
    String anlegen(@RequestParam String login, @RequestParam String passwort, @RequestParam Rolle rolle,
                   @RequestParam String person, Principal angemeldet, Model model, RedirectAttributes weiter) {
        try {
            benutzer.anlegen(new Login(angemeldet.getName()), login, passwort, rolle, PersonId.aus(person));
        } catch (IdentitaetsFehler e) {
            model.addAttribute("fehler", e.getMessage());
            model.addAttribute("eingabeLogin", login);
            return liste(model);
        }
        weiter.addFlashAttribute("meldung", "Benutzer „" + login.strip() + "“ angelegt.");
        return "redirect:/benutzer";
    }
}
