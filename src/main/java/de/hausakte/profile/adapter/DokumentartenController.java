package de.hausakte.profile.adapter;

import de.hausakte.profile.application.DokumentartenVerwaltung;
import de.hausakte.profile.domain.ProfilFehler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class DokumentartenController {

    private final DokumentartenVerwaltung arten;

    DokumentartenController(DokumentartenVerwaltung arten) {
        this.arten = arten;
    }

    @GetMapping("/dokumentarten")
    String ansicht(Model model) {
        if (!model.containsAttribute("yaml")) model.addAttribute("yaml", arten.yaml());
        model.addAttribute("arten", arten.alle());
        return "dokumentarten";
    }

    @PostMapping("/dokumentarten")
    String speichern(@RequestParam String yaml, Model model, RedirectAttributes weiter) {
        try {
            arten.speichern(yaml);
            weiter.addFlashAttribute("meldung", "Dokumentarten gespeichert.");
            return "redirect:/dokumentarten";
        } catch (ProfilFehler e) {
            model.addAttribute("fehler", e.getMessage() + " – nichts wurde geändert.");
            model.addAttribute("yaml", yaml);
            return ansicht(model);
        }
    }
}
