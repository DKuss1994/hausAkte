package de.hausakte.archive.adapter.web;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.DokumentKurz;
import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.domain.OrdnerFehler;
import de.hausakte.archive.domain.Ordnerbaum;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import de.hausakte.shared.DeutschesFormat;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Ordneransicht wie ein Dateimanager, Einordnen von Dokumenten, „Kann weg“-Liste. */
@Controller
class OrdnerController {

    record OrdnerZeile(String id, String name, int anzahl) {
    }

    record DokumentZeile(String id, String titel, String status, String erfasst, boolean hatVorschau) {
    }

    record Auswahl(String id, String name) {
    }

    private final Ablagestruktur struktur;
    private final AblageDienst ablage;
    private final Dokumentartenkatalog arten;
    private final Personen personen;
    private final org.springframework.context.ApplicationEventPublisher ereignisse;

    OrdnerController(Ablagestruktur struktur, AblageDienst ablage, Dokumentartenkatalog arten, Personen personen,
                     org.springframework.context.ApplicationEventPublisher ereignisse) {
        this.ereignisse = ereignisse;
        this.struktur = struktur;
        this.ablage = ablage;
        this.arten = arten;
        this.personen = personen;
    }

    @GetMapping("/ordner")
    String wurzel(Model model) {
        return ansicht(null, model);
    }

    @GetMapping("/ordner/{id}")
    String ordner(@PathVariable String id, Model model) {
        return ansicht(ordnerId(id), model);
    }

    private String ansicht(OrdnerId id, Model model) {
        Ordnerbaum baum = struktur.baum();
        if (id != null && baum.finde(id).isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        Map<OrdnerId, Integer> anzahl = struktur.anzahlJeOrdner();
        model.addAttribute("ordnerId", id == null ? null : id.toString());
        model.addAttribute("name", id == null ? "Ablage" : baum.finde(id).orElseThrow().name());
        model.addAttribute("kette", id == null ? List.of() : baum.kette(id).stream().map(o -> new Auswahl(o.id().toString(), o.name())).toList());
        model.addAttribute("unterordner", baum.kinder(id).stream()
                .map(o -> new OrdnerZeile(o.id().toString(), o.name(), baum.anzahlMitUnterordnern(o.id(), anzahl))).toList());
        model.addAttribute("dokumente", zeilen(id == null ? ablage.ohneOrdner() : ablage.imOrdner(id)));
        model.addAttribute("ziele", ziele(baum, id));
        model.addAttribute("kannWegAnzahl", id == null ? ablage.kannWeg().size() : 0);
        return "ordner";
    }

    @PostMapping("/ordner/neu")
    String anlegen(@RequestParam(required = false) String elternteil, @RequestParam String name, RedirectAttributes weiter) {
        OrdnerId eltern = leer(elternteil) ? null : ordnerId(elternteil);
        try {
            OrdnerId neu = struktur.anlegen(eltern, name);
            weiter.addFlashAttribute("meldung", "Ordner angelegt.");
            return "redirect:/ordner/" + neu;
        } catch (OrdnerFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
            return eltern == null ? "redirect:/ordner" : "redirect:/ordner/" + eltern;
        }
    }

    @PostMapping("/ordner/{id}/umbenennen")
    String umbenennen(@PathVariable String id, @RequestParam String name, RedirectAttributes weiter) {
        return ausfuehren(id, weiter, "Umbenannt.", () -> struktur.umbenennen(ordnerId(id), name));
    }

    @PostMapping("/ordner/{id}/verschieben")
    String verschieben(@PathVariable String id, @RequestParam(required = false) String ziel, RedirectAttributes weiter) {
        return ausfuehren(id, weiter, "Verschoben.", () -> struktur.verschieben(ordnerId(id), leer(ziel) ? null : ordnerId(ziel)));
    }

    @PostMapping("/ordner/{id}/loeschen")
    String loeschen(@PathVariable String id, RedirectAttributes weiter) {
        try {
            OrdnerId eltern = struktur.loeschen(ordnerId(id));
            weiter.addFlashAttribute("meldung", "Ordner gelöscht.");
            return eltern == null ? "redirect:/ordner" : "redirect:/ordner/" + eltern;
        } catch (OrdnerFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
            return "redirect:/ordner/" + id;
        }
    }

    /** Einordnen von der Detailseite: Art, Person und Ordner (leer = automatisch nach Dokumentart). */
    @PostMapping("/dokumente/{id}/einordnen")
    @Transactional
    String einordnen(@PathVariable String id, @RequestParam String art, @RequestParam(required = false) String person,
                     @RequestParam(required = false) String ordner, RedirectAttributes weiter) {
        DokumentId dokument = DokumentId.aus(id);
        Dokumentart dokumentart = arten.finde(art).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        try {
            if (dokumentart.kannWeg()) {
                struktur.alsKannWeg(dokument, art);
                ereignisse.publishEvent(new de.hausakte.archive.VonHandEingeordnet(dokument, art, null));
                weiter.addFlashAttribute("meldung", "Als „" + dokumentart.name() + "“ erkannt – das Papier kann weg.");
            } else {
                PersonAnsicht p = leer(person) ? null : personen.finde(PersonId.aus(person)).orElse(null);
                Set<PersonId> zugeordnet = p == null ? Set.of() : Set.of(p.id());
                if (!leer(ordner)) {
                    struktur.einsortieren(dokument, art, "Unsortiert", zugeordnet, null, null, null);
                    struktur.dokumentVerschieben(dokument, ordnerId(ordner));
                } else {
                    struktur.einsortieren(dokument, art, dokumentart.ziel(), zugeordnet, p == null ? null : p.id(),
                            p == null ? null : p.name(), null);
                }
                ereignisse.publishEvent(new de.hausakte.archive.VonHandEingeordnet(dokument, art, p == null ? null : p.id()));
                String pfad = ablage.finde(dokument).map(d -> struktur.baum().pfad(d.ordner())).orElse("");
                weiter.addFlashAttribute("meldung", "Abgelegt in: " + pfad);
            }
        } catch (OrdnerFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/dokumente/" + id;
    }

    @GetMapping("/kann-weg")
    String kannWeg(Model model) {
        model.addAttribute("dokumente", zeilen(ablage.kannWeg()));
        return "kann-weg";
    }

    @PostMapping("/kann-weg/loeschen")
    String kannWegLoeschen(RedirectAttributes weiter) {
        var liste = ablage.kannWeg();
        liste.forEach(d -> ablage.loeschen(d.id()));
        weiter.addFlashAttribute("meldung", liste.size() + " Dokument(e) gelöscht.");
        return "redirect:/kann-weg";
    }

    @PostMapping("/dokumente/{id}/loeschen")
    String dokumentLoeschen(@PathVariable String id, RedirectAttributes weiter) {
        var d = ablage.finde(DokumentId.aus(id)).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        ablage.loeschen(d.id());
        weiter.addFlashAttribute("meldung", "„" + d.titel() + "“ wurde gelöscht.");
        return d.ordner() == null ? "redirect:/ordner" : "redirect:/ordner/" + d.ordner();
    }

    /** Alle Ordner als Auswahlliste mit vollem Pfad (ohne den Ordner selbst und seine Unterordner). */
    static List<Auswahl> ziele(Ordnerbaum baum, OrdnerId ausser) {
        Set<OrdnerId> ausgeschlossen = ausser == null ? Set.of() : Set.copyOf(baum.mitUnterordnern(ausser));
        Collator deutsch = Collator.getInstance(Locale.GERMANY);
        return baum.alle().stream().filter(o -> !ausgeschlossen.contains(o.id()))
                .map(o -> new Auswahl(o.id().toString(), baum.pfad(o.id())))
                .sorted(Comparator.comparing(Auswahl::name, deutsch)).toList();
    }

    private static List<DokumentZeile> zeilen(List<DokumentKurz> liste) {
        return liste.stream().map(d -> new DokumentZeile(d.id().toString(), d.titel(), d.status(),
                DeutschesFormat.datumZeit(d.erfasstAm()), d.vorschauPfad() != null)).collect(Collectors.toList());
    }

    private String ausfuehren(String id, RedirectAttributes weiter, String erfolg, Runnable aktion) {
        try {
            aktion.run();
            weiter.addFlashAttribute("meldung", erfolg);
        } catch (OrdnerFehler e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return "redirect:/ordner/" + id;
    }

    private static boolean leer(String s) {
        return s == null || s.isBlank();
    }

    private static OrdnerId ordnerId(String text) {
        try {
            return OrdnerId.aus(text);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(NOT_FOUND);
        }
    }
}
