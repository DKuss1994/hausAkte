package de.hausakte.steuer.adapter;

import de.hausakte.steuer.application.SteuerAusfuellhilfe;
import de.hausakte.steuer.domain.Berechnung;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Steuer-Ausfüllhilfe eines Jahres: Werte aus den Belegen, Ergänzungen von Hand, Schätzung zusammen/einzeln. */
@Controller
class SteuerController {

    private final SteuerAusfuellhilfe hilfe;

    SteuerController(SteuerAusfuellhilfe hilfe) {
        this.hilfe = hilfe;
    }

    @GetMapping("/steuer/{jahr}/erklaerung")
    String erklaerung(@PathVariable int jahr, Model model) {
        if (!SteuerAusfuellhilfe.unterstuetzt(jahr)) throw new ResponseStatusException(NOT_FOUND, "Für " + jahr + " gibt es noch keine Steuerregeln.");
        var u = hilfe.uebersicht(jahr);
        model.addAttribute("u", u);
        model.addAttribute("jahr", jahr);
        model.addAttribute("v", u.vergleich());
        model.addAttribute("besser", u.vergleich().besser());
        model.addAttribute("fmt", new Format());
        return "steuererklaerung";
    }

    @PostMapping("/steuer/{jahr}/erklaerung")
    String speichern(@PathVariable int jahr, @RequestParam Map<String, String> formular, RedirectAttributes weiter) {
        if (!SteuerAusfuellhilfe.unterstuetzt(jahr)) throw new ResponseStatusException(NOT_FOUND);
        try {
            hilfe.speichern(jahr, formular);
            weiter.addFlashAttribute("meldung", "Gespeichert und neu berechnet.");
        } catch (IllegalArgumentException e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/steuer/" + jahr + "/erklaerung";
    }

    @GetMapping("/steuer/bescheide")
    String bescheide(Model model) {
        model.addAttribute("pruefungen", hilfe.bescheidpruefungen());
        model.addAttribute("fmt", new Format());
        return "steuerbescheide";
    }

    @PostMapping("/steuer/{jahr}/posten/{id}")
    String posten(@PathVariable int jahr, @PathVariable java.util.UUID id, @RequestParam String aktion,
                  @RequestParam(required = false) String betrag, RedirectAttributes weiter) {
        try {
            hilfe.postenAendern(id, aktion, betrag);
        } catch (IllegalArgumentException e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/steuer/" + jahr + "/erklaerung#belege";
    }

    /** Formatierung für die Seite. */
    static class Format {
        private static final Locale DE = Locale.GERMANY;

        public String euro(Long cent) {
            return cent == null ? "–" : euro((long) cent);
        }

        public String datum(java.time.LocalDate d) {
            return d == null ? "–" : d.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        }

        public String euro(long cent) {
            var f = NumberFormat.getNumberInstance(DE);
            f.setMinimumFractionDigits(2);
            f.setMaximumFractionDigits(2);
            return f.format(cent / 100.0) + " €";
        }

        /** Wert für ein Eingabefeld (ohne €). */
        public String feld(SteuerAusfuellhilfe.Feldwert f, Long wert) {
            if (wert == null) return "";
            if (f.art() == SteuerAusfuellhilfe.Feldart.ZAHL) return String.valueOf(wert);
            var nf = NumberFormat.getNumberInstance(DE);
            nf.setMinimumFractionDigits(2);
            nf.setMaximumFractionDigits(2);
            return nf.format(wert / 100.0);
        }

        public String name(Berechnung.Veranlagung v) {
            return v == Berechnung.Veranlagung.ZUSAMMEN ? "Zusammenveranlagung" : "Einzelveranlagung";
        }
    }
}
