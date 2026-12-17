package de.hausakte.identity.adapter.web;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.application.PersonenVerwaltung;
import de.hausakte.identity.domain.IdentitaetsFehler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class PersonenController {

    private final PersonenVerwaltung personen;

    PersonenController(PersonenVerwaltung personen) {
        this.personen = personen;
    }

    @GetMapping("/personen")
    String liste(Model model) {
        model.addAttribute("personen", personen.alle());
        return "personen";
    }

    @PostMapping("/personen")
    String anlegen(@RequestParam String name, RedirectAttributes weiter) {
        try {
            personen.anlegen(name);
            weiter.addFlashAttribute("meldung", "Person angelegt.");
        } catch (IdentitaetsFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/personen";
    }

    @PostMapping("/personen/{id}")
    String umbenennen(@PathVariable String id, @RequestParam String name, RedirectAttributes weiter) {
        try {
            personen.umbenennen(PersonId.aus(id), name);
            weiter.addFlashAttribute("meldung", "Gespeichert.");
        } catch (IdentitaetsFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/personen";
    }
}
