package de.hausakte.archive.adapter.web;

import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.shared.DeutschesFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Controller
class DokumenteController {

    record Zeile(String id, String titel, String status, String erfasst, String personen, boolean hatVorschau) {
    }

    record Verarbeitungsanzeige(String text, boolean hatPdf, List<String> warnungen, String konfidenz,
                                String fehlergrund, boolean kannNeuVerarbeitetWerden, boolean inArbeit) {
    }

    record OriginalZeile(int nr, String dateiname, String format, String groesse) {
    }

    private final AblageDienst ablage;
    private final Personen personen;
    private final Path daten;
    private final de.hausakte.archive.application.Ablagestruktur struktur;
    private final de.hausakte.profile.Dokumentartenkatalog arten;

    DokumenteController(AblageDienst ablage, Personen personen, @Value("${hausakte.daten.verzeichnis}") Path daten,
                        de.hausakte.archive.application.Ablagestruktur struktur, de.hausakte.profile.Dokumentartenkatalog arten) {
        this.ablage = ablage;
        this.personen = personen;
        this.struktur = struktur;
        this.arten = arten;
        this.daten = daten.toAbsolutePath().normalize();
    }

    @GetMapping("/dokumente")
    String liste(Model model) {
        Map<PersonId, String> namen = namen();
        model.addAttribute("dokumente", ablage.neueste(100).stream()
                .map(d -> new Zeile(d.id().toString(), d.titel(), d.status(), DeutschesFormat.datumZeit(d.erfasstAm()),
                        personenText(d.personen(), namen), d.vorschauPfad() != null))
                .toList());
        model.addAttribute("inArbeit", ablage.neueste(100).stream()
                .anyMatch(d -> "wartet".equals(d.status()) || "läuft".equals(d.status())));
        return "dokumente";
    }

    @GetMapping("/dokumente/{id}")
    String detail(@PathVariable String id, Model model) {
        var d = ablage.finde(dokumentId(id)).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        model.addAttribute("dokument", new Zeile(d.id().toString(), d.titel(), d.status(),
                DeutschesFormat.datumZeit(d.erfasstAm()), personenText(d.personen(), namen()), d.vorschauPfad() != null));
        model.addAttribute("verarbeitung", new Verarbeitungsanzeige(d.text(), d.pdfPfad() != null, d.warnungen(),
                d.konfidenz() == null ? null : String.format(java.util.Locale.GERMANY, "%.0f %%", d.konfidenz()),
                d.fehlergrund(), d.kannNeuVerarbeitetWerden(), !d.kannNeuVerarbeitetWerden()));
        model.addAttribute("erfasstVon", d.erfasstVon());
        var baum = struktur.baum();
        model.addAttribute("arten", arten.alle());
        model.addAttribute("art", d.art());
        model.addAttribute("artName", d.art() == null ? null : arten.finde(d.art()).map(a -> a.name()).orElse(d.art()));
        model.addAttribute("kannWeg", d.kannWeg());
        model.addAttribute("ordnerPfad", d.ordner() == null ? null : baum.finde(d.ordner()).map(o -> baum.pfad(o.id())).orElse(null));
        model.addAttribute("ordnerId", d.ordner() == null ? null : d.ordner().toString());
        model.addAttribute("personenAuswahl", personen.alle());
        model.addAttribute("personId", d.personen().stream().findFirst().map(Object::toString).orElse(""));
        model.addAttribute("ziele", OrdnerController.ziele(baum, null));
        model.addAttribute("originale", d.originale().stream()
                .map(o -> new OriginalZeile(o.nr(), o.dateiname(), o.format().name(), DeutschesFormat.groesse(o.groesse())))
                .toList());
        return "dokument";
    }

    @GetMapping("/dokumente/{id}/original/{nr}")
    ResponseEntity<Resource> original(@PathVariable String id, @PathVariable int nr) {
        OriginalDatei original = ablage.finde(dokumentId(id)).stream()
                .flatMap(d -> d.originale().stream()).filter(o -> o.nr() == nr).findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        Path datei = daten.resolve(original.pfad()).normalize();
        if (!datei.startsWith(daten)) {
            throw new ResponseStatusException(NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(original.format().medientyp()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(original.dateiname(), StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(datei));
    }

    @GetMapping("/dokumente/{id}/pdf")
    ResponseEntity<Resource> pdf(@PathVariable String id) {
        var d = ablage.finde(dokumentId(id)).filter(x -> x.pdfPfad() != null)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return datei(d.pdfPfad(), MediaType.APPLICATION_PDF, d.titel() + ".pdf");
    }

    @GetMapping("/dokumente/{id}/vorschau")
    ResponseEntity<Resource> vorschau(@PathVariable String id) {
        var d = ablage.finde(dokumentId(id)).filter(x -> x.vorschauPfad() != null)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return datei(d.vorschauPfad(), MediaType.IMAGE_JPEG, d.titel() + ".jpg");
    }

    @PostMapping("/dokumente/{id}/neu-verarbeiten")
    @Transactional
    String neuVerarbeiten(@PathVariable String id) {
        try {
            ablage.neuVerarbeiten(dokumentId(id));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return "redirect:/dokumente/" + id;
    }

    private ResponseEntity<Resource> datei(String relativ, MediaType typ, String dateiname) {
        Path datei = daten.resolve(relativ).normalize();
        if (!datei.startsWith(daten) || !Files.exists(datei)) {
            throw new ResponseStatusException(NOT_FOUND);
        }
        return ResponseEntity.ok().contentType(typ)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(dateiname, StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(datei));
    }

    private Map<PersonId, String> namen() {
        return personen.alle().stream().collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
    }

    private static String personenText(Set<PersonId> ids, Map<PersonId, String> namen) {
        if (ids.isEmpty()) return "wird erkannt";
        return ids.stream().map(id -> namen.getOrDefault(id, "?")).sorted().collect(Collectors.joining(", "));
    }

    private static DokumentId dokumentId(String text) {
        try {
            return DokumentId.aus(text);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(NOT_FOUND);
        }
    }
}
