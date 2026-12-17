package de.hausakte.fristen.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.fristen.application.FristRepository;
import de.hausakte.fristen.domain.Frist;
import de.hausakte.fristen.domain.Fristart;
import de.hausakte.fristen.domain.FristenIcs;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@Controller
class FristenController {

    record Zeile(String id, String dokumentId, String titel, String datum, String art, String beschreibung, String stufe,
                 boolean unsicher, boolean erledigt) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("EE dd.MM.yyyy", java.util.Locale.GERMAN);
    private final FristRepository fristen;

    FristenController(FristRepository fristen) {
        this.fristen = fristen;
    }

    @GetMapping("/fristen")
    String liste(Model model) {
        var alle = zeilen(fristen.alle());
        model.addAttribute("offen", alle.stream().filter(z -> !z.erledigt()).toList());
        model.addAttribute("erledigt", alle.stream().filter(Zeile::erledigt).toList());
        return "fristen";
    }

    /** Fristen eines Dokuments als HTML-Baustein (wird in die Detailseite geladen). */
    @GetMapping("/fristen/dokument/{id}")
    String fuerDokument(@PathVariable String id, Model model) {
        model.addAttribute("dokumentId", id);
        model.addAttribute("fristen", zeilen(fristen.fuerDokument(DokumentId.aus(id))));
        model.addAttribute("arten", Fristart.values());
        return "fristen-dokument :: fristen";
    }

    @PostMapping("/fristen/dokument/{id}")
    String anlegen(@PathVariable String id, @RequestParam String datum, @RequestParam(defaultValue = "") String uhrzeit,
                   @RequestParam Fristart art, @RequestParam(defaultValue = "") String text, RedirectAttributes weiter) {
        try {
            LocalTime zeit = uhrzeit.isBlank() ? null : LocalTime.parse(uhrzeit);
            fristen.manuellAnlegen(DokumentId.aus(id), new Frist(LocalDate.parse(datum), zeit, art,
                    text.isBlank() ? art.anzeige() : text.strip(), false));
            weiter.addFlashAttribute("meldung", "Frist eingetragen.");
        } catch (DateTimeParseException e) {
            weiter.addFlashAttribute("fehler", "Bitte ein gültiges Datum angeben.");
        }
        return "redirect:/dokumente/" + id;
    }

    @PostMapping("/fristen/{id}/erledigt")
    String erledigt(@PathVariable String id, @RequestParam(defaultValue = "true") boolean erledigt,
                    @RequestParam(defaultValue = "/fristen") String zurueck) {
        fristen.erledigt(UUID.fromString(id), erledigt);
        return "redirect:" + (zurueck.startsWith("/") && !zurueck.startsWith("//") ? zurueck : "/fristen");
    }

    @GetMapping("/fristen.ics")
    ResponseEntity<byte[]> ics() {
        var eintraege = fristen.alle().stream().filter(f -> !f.erledigt())
                .map(f -> new FristenIcs.Eintrag(f.id(), f.frist(), f.titel())).toList();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/calendar; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("Fristen.ics").build().toString())
                .body(FristenIcs.text(eintraege, Instant.now()).getBytes(StandardCharsets.UTF_8));
    }

    private static List<Zeile> zeilen(List<FristRepository.Gespeichert> liste) {
        LocalDate heute = LocalDate.now(ZoneId.of("Europe/Berlin"));
        return liste.stream().map(f -> new Zeile(f.id().toString(), f.dokument().toString(), f.titel(),
                TAG.format(f.frist().datum()) + (f.frist().uhrzeit() == null ? "" : ", " + f.frist().uhrzeit() + " Uhr"),
                f.frist().art().anzeige(), f.frist().beschreibung(),
                f.erledigt() ? "" : Frist.dringlichkeit(f.frist().datum(), heute).name().toLowerCase(), f.frist().unsicher(), f.erledigt()))
                .toList();
    }
}
