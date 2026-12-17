package de.hausakte.archive.adapter.web;

import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Ordner;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.HashSet;
import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Ein Ordner samt Unterordnern als ZIP. */
@Controller
class OrdnerExportController {

    private final Ablagestruktur struktur;
    private final DokumentSuche bestand;
    private final ZipPaket zip;

    OrdnerExportController(Ablagestruktur struktur, DokumentSuche bestand, ZipPaket zip) {
        this.struktur = struktur;
        this.bestand = bestand;
        this.zip = zip;
    }

    @GetMapping("/ordner/{id}.zip")
    ResponseEntity<StreamingResponseBody> zip(@PathVariable String id) {
        OrdnerId wurzel;
        try {
            wurzel = OrdnerId.aus(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(NOT_FOUND);
        }
        var baum = struktur.baum();
        Ordner start = baum.finde(wurzel).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var enthalten = new HashSet<>(baum.mitUnterordnern(wurzel));
        int tiefe = baum.kette(wurzel).size() - 1;
        var eintraege = bestand.bestand().stream().filter(b -> b.ordner() != null && enthalten.contains(b.ordner()))
                .map(b -> {
                    List<String> pfad = baum.kette(b.ordner()).stream().skip(tiefe).map(Ordner::name).toList();
                    return new ZipPaket.Eintrag(b.id(), pfad, b.datum(), b.titel(), List.of(String.join(" / ", pfad)));
                }).toList();
        return zip.antwort(start.name() + ".zip", List.of("ordner"), eintraege);
    }
}
