package de.hausakte.archive.adapter.web;

import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Aufbewahrung;
import de.hausakte.archive.domain.Steuerjahr;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Steuer-Jahresmappe (Seite + ZIP) und Aufbewahrungs-Übersicht (Richtwerte). */
@Controller
class SteuerUndAufbewahrungController {

    record Zeile(String id, String titel, String art, String person, LocalDate datum, String datumText, String bis, String stand) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private final DokumentSuche bestand;
    private final Dokumentartenkatalog arten;
    private final Personen personen;
    private final ZipPaket zip;

    SteuerUndAufbewahrungController(DokumentSuche bestand, Dokumentartenkatalog arten, Personen personen, ZipPaket zip) {
        this.bestand = bestand;
        this.arten = arten;
        this.personen = personen;
        this.zip = zip;
    }

    @GetMapping("/steuer")
    String steuer(@RequestParam(required = false) Integer jahr, Model model) {
        var alle = steuerdokumente();
        var jahre = new TreeSet<Integer>(Comparator.reverseOrder());
        alle.forEach(z -> jahre.add(z.jahr()));
        int gewaehlt = jahr != null ? jahr : jahre.stream().filter(j -> j < heute().getYear()).findFirst()
                .orElse(jahre.isEmpty() ? heute().getYear() - 1 : jahre.first());
        jahre.add(gewaehlt);
        Map<String, List<Zeile>> jePerson = new TreeMap<>();
        alle.stream().filter(z -> z.jahr() == gewaehlt).map(Steuerzeile::zeile)
                .sorted(Comparator.comparing(Zeile::art).thenComparing(Zeile::datum))
                .forEach(z -> jePerson.computeIfAbsent(z.person().isEmpty() ? "Ohne Person" : z.person(), k -> new ArrayList<>()).add(z));
        model.addAttribute("jahre", jahre);
        model.addAttribute("jahr", gewaehlt);
        model.addAttribute("steuerhilfe", gewaehlt >= 2026); // Regeln gibt es ab 2026 (docs/steuer)
        model.addAttribute("jePerson", jePerson);
        model.addAttribute("anzahl", jePerson.values().stream().mapToInt(List::size).sum());
        return "steuer";
    }

    @GetMapping("/steuer/{jahr}.zip")
    ResponseEntity<StreamingResponseBody> steuerZip(@PathVariable int jahr) {
        var eintraege = steuerdokumente().stream().filter(z -> z.jahr() == jahr).map(Steuerzeile::zeile).map(z -> {
            String person = z.person().isEmpty() ? "Ohne Person" : z.person();
            return new ZipPaket.Eintrag(de.hausakte.archive.DokumentId.aus(z.id()), List.of(person, z.art()), z.datum(), z.titel(),
                    List.of(person, z.art()));
        }).toList();
        return zip.antwort("Steuer-" + jahr + ".zip", List.of("person", "dokumentart"), eintraege);
    }

    @GetMapping("/aufbewahrung")
    String aufbewahrung(Model model) {
        LocalDate heute = heute();
        Map<String, Dokumentart> artJe = artenJe();
        Map<Aufbewahrung.Stand, List<Zeile>> jeStand = new TreeMap<>();
        for (var b : bestand.bestand()) {
            Dokumentart art = b.art() == null ? null : artJe.get(b.art());
            Integer jahre = art == null ? null : art.aufbewahrungJahre();
            var stand = Aufbewahrung.stand(b.datum(), jahre, heute);
            if (stand == Aufbewahrung.Stand.DAUERHAFT || stand == Aufbewahrung.Stand.AUFBEWAHREN) continue;
            jeStand.computeIfAbsent(stand, k -> new ArrayList<>()).add(new Zeile(b.id().toString(), b.titel(),
                    art == null ? "" : art.name(), personenText(b.personen()), b.datum(), TAG.format(b.datum()),
                    TAG.format(Aufbewahrung.bis(b.datum(), jahre)), stand.name()));
        }
        jeStand.values().forEach(l -> l.sort(Comparator.comparing(Zeile::datum)));
        model.addAttribute("darfWeg", jeStand.getOrDefault(Aufbewahrung.Stand.DARF_WEG, List.of()));
        model.addAttribute("bald", jeStand.getOrDefault(Aufbewahrung.Stand.BALD, List.of()));
        model.addAttribute("regeln", arten.alle().stream().filter(a -> !a.kannWeg()).sorted(Comparator.comparing(Dokumentart::name)).toList());
        return "aufbewahrung";
    }

    private record Steuerzeile(int jahr, Zeile zeile) {
    }

    private List<Steuerzeile> steuerdokumente() {
        Map<String, Dokumentart> artJe = artenJe();
        return bestand.bestand().stream().filter(b -> b.art() != null && artJe.containsKey(b.art()) && artJe.get(b.art()).steuerrelevant())
                .map(b -> new Steuerzeile(Steuerjahr.bestimme(b.datum(), b.jahrImText()), new Zeile(b.id().toString(), b.titel(),
                        artJe.get(b.art()).name(), personenText(b.personen()), b.datum(), TAG.format(b.datum()), "", "")))
                .toList();
    }

    private Map<String, Dokumentart> artenJe() {
        return arten.alle().stream().collect(Collectors.toMap(Dokumentart::schluessel, a -> a));
    }

    private String personenText(java.util.Set<de.hausakte.identity.PersonId> ids) {
        var namen = personen.alle().stream().collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
        return ids.stream().map(namen::get).filter(Objects::nonNull).sorted().collect(Collectors.joining(", "));
    }

    private static LocalDate heute() {
        return LocalDate.now(ZoneId.of("Europe/Berlin"));
    }
}
