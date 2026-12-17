package de.hausakte.capture.adapter.web;

import de.hausakte.capture.application.Aufnahme;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.capture.domain.Bildqualitaet;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Fotografieren mit dem Handy: Seite für Seite aufnehmen, sofort prüfen, zusammen als ein Dokument speichern. */
@Controller
class AufnahmeController {

    static final String UNLESBAR = "Das Foto konnte nicht gelesen werden.";

    record Pruefantwort(boolean inOrdnung, List<String> hinweise) {
    }

    private final ErfassungsDienst dienst;
    private final Personen personen;

    AufnahmeController(ErfassungsDienst dienst, Personen personen) {
        this.dienst = dienst;
        this.personen = personen;
    }

    @GetMapping("/aufnehmen")
    String seite(Model model) {
        model.addAttribute("personen", personen.alle());
        return "aufnehmen";
    }

    /** Prüft ein (vom Handy verkleinertes) Foto; {@code breite}/{@code hoehe} sind die Maße des Originals. */
    @PostMapping("/api/aufnahme/pruefen")
    @ResponseBody
    Pruefantwort pruefen(@RequestParam MultipartFile bild, @RequestParam(defaultValue = "0") int breite,
                         @RequestParam(defaultValue = "0") int hoehe) {
        BufferedImage gelesen;
        try (InputStream inhalt = bild.getInputStream()) {
            gelesen = ImageIO.read(inhalt);
        } catch (IOException | RuntimeException e) {
            gelesen = null;
        }
        if (gelesen == null) return new Pruefantwort(false, List.of(UNLESBAR));
        var p = Bildqualitaet.pruefe(gelesen, breite, hoehe);
        return new Pruefantwort(p.inOrdnung(), p.hinweise());
    }

    @PostMapping("/api/aufnahme")
    @ResponseBody
    ErfassungController.Antwort speichern(@RequestParam List<MultipartFile> seiten,
                                          @RequestParam(required = false) String person,
                                          @RequestParam(defaultValue = "false") boolean erzwingen, Principal benutzer) {
        return ErfassungController.Antwort.von(erfasse(seiten, person, erzwingen, benutzer));
    }

    /** Rückfall ohne JavaScript. */
    @PostMapping("/aufnehmen")
    String formular(@RequestParam List<MultipartFile> seiten, @RequestParam(required = false) String person,
                    Principal benutzer, Model model) {
        var nichtLeer = seiten.stream().filter(s -> !s.isEmpty()).toList();
        if (!nichtLeer.isEmpty()) model.addAttribute("ergebnis", ErfassungController.Antwort.von(erfasse(nichtLeer, person, false, benutzer)));
        return seite(model);
    }

    private de.hausakte.capture.application.ErfassungsErgebnis erfasse(List<MultipartFile> seiten, String person,
                                                                     boolean erzwingen, Principal benutzer) {
        Optional<PersonId> vorbelegt = person == null || person.isBlank() ? Optional.empty() : Optional.of(PersonId.aus(person));
        var offen = new ArrayList<InputStream>();
        try {
            var liste = new ArrayList<Aufnahme.Seite>();
            for (MultipartFile s : seiten) {
                InputStream inhalt = s.getInputStream();
                offen.add(inhalt);
                liste.add(new Aufnahme.Seite(s.getOriginalFilename() == null ? "Foto.jpg" : s.getOriginalFilename(), inhalt));
            }
            return dienst.erfasseAufnahme(new Aufnahme(liste, vorbelegt, erzwingen, benutzer.getName()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            for (InputStream i : offen) {
                try { i.close(); } catch (IOException ignoriert) { /* nichts zu tun */ }
            }
        }
    }
}
