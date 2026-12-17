package de.hausakte.capture.adapter.web;

import de.hausakte.archive.DokumentId;
import de.hausakte.capture.application.Eingang;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.capture.application.ErfassungsErgebnis;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
class ErfassungController {

    /** Antwort für die Upload-Seite (JSON) und die Ergebnisliste ohne JavaScript. */
    record Antwort(String art, String dateiname, String meldung, String dokumentId, String vorhandenesId) {
        static Antwort von(ErfassungsErgebnis e) {
            return new Antwort(e.art().name(), e.dateiname(), e.meldung(),
                    e.dokument().map(DokumentId::toString).orElse(null),
                    e.vorhandenes().map(DokumentId::toString).orElse(null));
        }
    }

    private final ErfassungsDienst dienst;
    private final Personen personen;

    ErfassungController(ErfassungsDienst dienst, Personen personen) {
        this.dienst = dienst;
        this.personen = personen;
    }

    @GetMapping("/hochladen")
    String seite(Model model) {
        model.addAttribute("personen", personen.alle());
        return "hochladen";
    }

    /** Eine Datei pro Anfrage – so kann die Seite den Fortschritt je Datei anzeigen. */
    @PostMapping("/api/erfassung")
    @ResponseBody
    ResponseEntity<List<Antwort>> erfassen(@RequestParam MultipartFile datei,
                                           @RequestParam(required = false) String person,
                                           @RequestParam(defaultValue = "false") boolean erzwingen,
                                           @RequestParam(required = false) java.util.UUID stapel,
                                           @RequestParam(defaultValue = "0") int position,
                                           Principal benutzer) {
        return ResponseEntity.ok(erfasse(datei, person, erzwingen, benutzer, stapel, position));
    }

    /** Rückfall ohne JavaScript: mehrere Dateien in einem Formular. */
    @PostMapping("/hochladen")
    String formular(@RequestParam("dateien") List<MultipartFile> dateien,
                    @RequestParam(required = false) String person, Principal benutzer, Model model) {
        var ergebnisse = new ArrayList<Antwort>();
        var stapel = dateien.size() > 1 ? java.util.UUID.randomUUID() : null;
        int position = 0;
        for (MultipartFile datei : dateien) {
            if (!datei.isEmpty()) ergebnisse.addAll(erfasse(datei, person, false, benutzer, stapel, position++));
        }
        model.addAttribute("ergebnisse", ergebnisse);
        model.addAttribute("personen", personen.alle());
        return "hochladen";
    }

    private List<Antwort> erfasse(MultipartFile datei, String person, boolean erzwingen, Principal benutzer,
                                  java.util.UUID stapel, int position) {
        Optional<PersonId> vorbelegt = person == null || person.isBlank() ? Optional.empty() : Optional.of(PersonId.aus(person));
        String name = datei.getOriginalFilename() == null ? "Datei" : datei.getOriginalFilename();
        try (InputStream inhalt = datei.getInputStream()) {
            return dienst.erfasse(new Eingang(name, inhalt, vorbelegt, erzwingen, benutzer.getName(), stapel, position))
                    .stream().map(Antwort::von).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
