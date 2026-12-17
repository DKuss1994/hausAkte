package de.hausakte.dubletten.adapter;

import de.hausakte.dubletten.application.DublettenRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@Controller
class DublettenController {

    private final DublettenRepository repository;

    DublettenController(DublettenRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/dubletten")
    String liste(Model model) {
        model.addAttribute("paare", repository.offene());
        return "dubletten";
    }

    /** Hinweis-Baustein für die Detailseite. */
    @GetMapping("/dubletten/dokument/{id}")
    String fuerDokument(@PathVariable UUID id, Model model) {
        model.addAttribute("dokumentId", id);
        model.addAttribute("paare", repository.offeneFuer(id));
        return "dubletten-dokument :: hinweis";
    }

    @PostMapping("/dubletten/{id}/keine")
    String keine(@PathVariable UUID id, @RequestParam(defaultValue = "/dubletten") String zurueck) {
        repository.keineDublette(id);
        return "redirect:" + (zurueck.startsWith("/") && !zurueck.startsWith("//") ? zurueck : "/dubletten");
    }
}
