package de.hausakte.archive.adapter.web;

import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Status;
import de.hausakte.archive.domain.Uebersicht;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** „Übersicht“: aufklappbarer Baum über alles, drei Sichten, Inventarliste als CSV und Markdown. */
@Controller
class UebersichtController {

    private final DokumentSuche bestand;
    private final Ablagestruktur struktur;
    private final Dokumentartenkatalog arten;
    private final Personen personen;

    UebersichtController(DokumentSuche bestand, Ablagestruktur struktur, Dokumentartenkatalog arten, Personen personen) {
        this.bestand = bestand;
        this.struktur = struktur;
        this.arten = arten;
        this.personen = personen;
    }

    @GetMapping("/uebersicht")
    String ansicht(@RequestParam(defaultValue = "ordner") String sicht, Model model) {
        var eintraege = eintraege();
        model.addAttribute("sicht", sicht);
        model.addAttribute("wurzeln", switch (sicht) {
            case "art" -> Uebersicht.nachArt(eintraege);
            case "zeit" -> Uebersicht.nachZeit(eintraege);
            default -> Uebersicht.nachOrdnern(struktur.baum(), eintraege);
        });
        model.addAttribute("gesamt", eintraege.size());
        return "uebersicht";
    }

    @GetMapping("/uebersicht.csv")
    ResponseEntity<byte[]> csv() {
        String text = "﻿" + Uebersicht.alsCsv(struktur.baum(), eintraege());
        return datei(text.getBytes(StandardCharsets.UTF_8), "hausAkte-Inventar.csv", "text/csv; charset=UTF-8");
    }

    @GetMapping("/uebersicht.md")
    ResponseEntity<byte[]> markdown() {
        String text = Uebersicht.alsMarkdown(Uebersicht.nachOrdnern(struktur.baum(), eintraege()));
        return datei(text.getBytes(StandardCharsets.UTF_8), "hausAkte-Inventar.md", "text/markdown; charset=UTF-8");
    }

    private List<Uebersicht.Eintrag> eintraege() {
        Map<String, String> artNamen = arten.alle().stream().collect(Collectors.toMap(Dokumentart::schluessel, Dokumentart::name));
        var namen = personen.alle().stream().collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
        return bestand.bestand().stream().map(b -> new Uebersicht.Eintrag(b.id(), b.titel(), b.ordner(), b.art(),
                b.art() == null ? null : artNamen.getOrDefault(b.art(), b.art()),
                b.personen().stream().map(namen::get).filter(Objects::nonNull).sorted().collect(Collectors.joining(", ")),
                b.datum(), b.status() == Status.KLAERUNG_NOETIG || b.status() == Status.BITTE_BESTAETIGEN)).toList();
    }

    private static ResponseEntity<byte[]> datei(byte[] inhalt, String name, String typ) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(typ))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(inhalt);
    }
}
