package de.hausakte.archive.adapter.web;

import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Status;
import de.hausakte.archive.domain.Suchanfrage;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
class SucheController {

    record Zeile(String id, String titel, String ausschnittHtml, String datum, String art, String status, boolean hatVorschau) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    static final int HOECHSTENS = 100;

    private final DokumentSuche suche;
    private final Ablagestruktur struktur;
    private final Dokumentartenkatalog arten;
    private final Personen personen;

    private final de.hausakte.archive.application.GespeicherteSuchen gespeichert;
    private final ZipPaket zip;

    SucheController(DokumentSuche suche, Ablagestruktur struktur, Dokumentartenkatalog arten, Personen personen,
                    de.hausakte.archive.application.GespeicherteSuchen gespeichert, ZipPaket zip) {
        this.gespeichert = gespeichert;
        this.zip = zip;
        this.suche = suche;
        this.struktur = struktur;
        this.arten = arten;
        this.personen = personen;
    }

    @GetMapping("/suche")
    String suche(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String person,
                 @RequestParam(defaultValue = "") String ordner, @RequestParam(defaultValue = "") String art,
                 @RequestParam(defaultValue = "") String von, @RequestParam(defaultValue = "") String bis,
                 @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String schnell,
                 @RequestParam(defaultValue = "") String sort, Model model,
                 jakarta.servlet.http.HttpServletRequest request) {
        var anfrage = anfrage(q, person, ordner, art, von, bis, status, schnell, sort);
        Map<String, String> artNamen = artNamen();

        long start = System.nanoTime();
        var treffer = treffer(anfrage, schnell, HOECHSTENS);
        model.addAttribute("dauerMs", (System.nanoTime() - start) / 1_000_000);
        model.addAttribute("treffer", treffer.stream().map(t -> new Zeile(t.id().toString(), t.titel(),
                Suchanfrage.ausschnittAlsHtml(t.ausschnitt()), TAG.format(t.datum()),
                t.art() == null ? "" : artNamen.getOrDefault(t.art(), t.art()), t.status().anzeige(), t.hatVorschau())).toList());
        model.addAttribute("gesucht", anfrage.text() != null || anfrage.hatFilter() || !schnell.isBlank());
        model.addAttribute("q", q);
        model.addAttribute("person", person);
        model.addAttribute("ordner", ordner);
        model.addAttribute("art", art);
        model.addAttribute("von", anfrage.von() == null ? "" : anfrage.von().toString());
        model.addAttribute("bis", anfrage.bis() == null ? "" : anfrage.bis().toString());
        model.addAttribute("status", status);
        model.addAttribute("sort", anfrage.sortierung().name());
        model.addAttribute("personen", personen.alle());
        model.addAttribute("ziele", OrdnerController.ziele(struktur.baum(), null));
        model.addAttribute("arten", arten.alle());
        model.addAttribute("gespeichert", gespeichert.alle());
        model.addAttribute("abfrage", request.getQueryString() == null ? "" : request.getQueryString());
        model.addAttribute("statusListe", Arrays.stream(Status.values()).map(s -> List.of(s.name(), s.anzeige())).toList());
        return "suche";
    }

    static final int HOECHSTENS_ZIP = 1000;

    @GetMapping("/suche.zip")
    org.springframework.http.ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> alsZip(
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String person,
            @RequestParam(defaultValue = "") String ordner, @RequestParam(defaultValue = "") String art,
            @RequestParam(defaultValue = "") String von, @RequestParam(defaultValue = "") String bis,
            @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String schnell,
            @RequestParam(defaultValue = "") String sort) {
        var artNamen = artNamen();
        var eintraege = treffer(anfrage(q, person, ordner, art, von, bis, status, schnell, sort), schnell, HOECHSTENS_ZIP).stream()
                .map(t -> {
                    String artName = t.art() == null ? "Ohne Art" : artNamen.getOrDefault(t.art(), t.art());
                    return new ZipPaket.Eintrag(t.id(), List.of(artName), t.datum(), t.titel(), List.of(artName));
                }).toList();
        return zip.antwort("Suche.zip", List.of("dokumentart"), eintraege);
    }

    @org.springframework.web.bind.annotation.PostMapping("/suche/speichern")
    String speichern(@RequestParam String name, @RequestParam(defaultValue = "") String abfrage,
                     org.springframework.web.servlet.mvc.support.RedirectAttributes weiter) {
        String n = name.strip();
        String a = erlaubteAbfrage(abfrage);
        if (n.isEmpty() || n.length() > 60 || a.isEmpty()) {
            weiter.addFlashAttribute("fehler", "Bitte einen Namen (bis 60 Zeichen) angeben und vorher etwas suchen.");
        } else {
            gespeichert.speichern(n, a);
            weiter.addFlashAttribute("meldung", "Suche „" + n + "“ gespeichert.");
        }
        return "redirect:/suche" + (a.isEmpty() ? "" : "?" + a);
    }

    @org.springframework.web.bind.annotation.PostMapping("/suche/gespeichert/{id}/loeschen")
    String gespeichertLoeschen(@org.springframework.web.bind.annotation.PathVariable java.util.UUID id) {
        gespeichert.loeschen(id);
        return "redirect:/suche";
    }

    private static final java.util.Set<String> SCHLUESSEL = java.util.Set.of("q", "person", "ordner", "art", "von", "bis", "status",
            "schnell", "sort");

    /** Nur bekannte, nicht leere Parameter – neu kodiert. */
    static String erlaubteAbfrage(String abfrage) {
        var b = org.springframework.web.util.UriComponentsBuilder.newInstance();
        org.springframework.web.util.UriComponentsBuilder.fromUriString("/?" + abfrage).build(true).getQueryParams()
                .forEach((k, werte) -> werte.stream().filter(w -> w != null && !w.isBlank()).findFirst().ifPresent(w -> {
                    if (SCHLUESSEL.contains(k)) b.queryParam(k, java.net.URLDecoder.decode(w, java.nio.charset.StandardCharsets.UTF_8));
                }));
        String q = b.encode().build().getQuery();
        return q == null ? "" : q;
    }

    private Suchanfrage anfrage(String q, String person, String ordner, String art, String von, String bis, String status,
                                String schnell, String sort) {
        var anfrage = Suchanfrage.aus(q, person, ordner, art, von, bis, status, schnell, LocalDate.now(ZoneId.of("Europe/Berlin")));
        if (!sort.isBlank()) {
            anfrage = Arrays.stream(Suchanfrage.Sortierung.values()).filter(s -> s.name().equalsIgnoreCase(sort)).findFirst()
                    .map(anfrage::sortiertNach).orElse(anfrage);
        }
        return anfrage;
    }

    private List<DokumentSuche.Treffer> treffer(Suchanfrage anfrage, String schnell, int hoechstens) {
        if (anfrage.text() == null && !anfrage.hatFilter() && schnell.isBlank()) return List.of();
        var baum = struktur.baum();
        List<OrdnerId> ordnerFilter = anfrage.ordner() == null || baum.finde(anfrage.ordner()).isEmpty()
                ? List.of() : baum.mitUnterordnern(anfrage.ordner());
        return suche.suche(anfrage, ordnerFilter, hoechstens);
    }

    private Map<String, String> artNamen() {
        return arten.alle().stream().collect(Collectors.toMap(Dokumentart::schluessel, Dokumentart::name));
    }
}
