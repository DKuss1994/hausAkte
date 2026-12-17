package de.hausakte.classification.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.classification.application.DokumentErkennen;

import de.hausakte.classification.application.KlaerungRepository;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Klärungs-Inbox: offene Fragen mit Vorschau, Vorschlägen und freier Wahl. */
@Controller
class KlaerungController {

    record Frage(String id, String dokumentId, String titel, String frage, boolean hatVorschau, List<Knopf> vorschlaege,
                 List<String> gruende) {
    }

    record Knopf(String art, String person, String text) {
    }

    private final KlaerungRepository klaerungen;
    private final DokumentErkennen erkennen;
    private final de.hausakte.archive.Stapelablage stapel;
    private final de.hausakte.jobs.Warteschlange warteschlange;
    private final Ablage ablage;
    private final Dokumentartenkatalog arten;
    private final Personen personen;

    KlaerungController(KlaerungRepository klaerungen, DokumentErkennen erkennen, Ablage ablage, Dokumentartenkatalog arten,
                       Personen personen, de.hausakte.archive.Stapelablage stapel, de.hausakte.jobs.Warteschlange warteschlange) {
        this.stapel = stapel;
        this.warteschlange = warteschlange;
        this.klaerungen = klaerungen;
        this.erkennen = erkennen;
        this.ablage = ablage;
        this.arten = arten;
        this.personen = personen;
    }

    @GetMapping("/klaerungen")
    String liste(Model model) {
        Map<PersonId, String> namen = personen.alle().stream().collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
        Map<String, String> artNamen = arten.alle().stream().collect(Collectors.toMap(Dokumentart::schluessel, Dokumentart::name));
        model.addAttribute("fragen", klaerungen.offene().stream().map(k -> {
            var d = ablage.finde(k.dokument());
            return new Frage(k.id().toString(), k.dokument().toString(), d.map(x -> x.titel()).orElse("?"), k.frage(),
                    d.map(x -> x.vorschauPfad() != null).orElse(false),
                    k.vorschlaege().stream().map(v -> new Knopf(v.art(), v.person() == null ? "" : v.person().toString(),
                            v.art().startsWith("__") ? v.text()
                                    : v.person() != null && k.frage().startsWith("Wem")
                                    ? namen.getOrDefault(v.person(), v.text())
                                    : artNamen.getOrDefault(v.art(), v.text()))).toList(),
                    k.gruende());
        }).toList());
        model.addAttribute("arten", arten.alle());
        model.addAttribute("personen", personen.alle());
        return "klaerungen";
    }

    @PostMapping("/klaerungen/{id}")
    @Transactional
    String antworten(@PathVariable String id, @RequestParam String art, @RequestParam(required = false) String person,
                     Principal benutzer, RedirectAttributes weiter) {
        if (art.startsWith(de.hausakte.classification.application.StapelPruefen.ZUSAMMEN)
                || art.equals(de.hausakte.classification.application.StapelPruefen.GETRENNT)) {
            var k = klaerungen.finde(UUID.fromString(id)).orElseThrow();
            if (art.equals(de.hausakte.classification.application.StapelPruefen.GETRENNT)) {
                klaerungen.speichern(k.beantwortet(new de.hausakte.classification.application.Klaerung.Antwort(art, null,
                        benutzer.getName(), java.time.Instant.now())));
                warteschlange.einreihen(DokumentErkennen.SCHRITT, k.dokument().wert(), de.hausakte.jobs.Prioritaet.NEU);
                weiter.addFlashAttribute("meldung", "Bleibt ein eigenes Dokument – wird jetzt erkannt.");
            } else {
                DokumentId davor = DokumentId.aus(art.substring(de.hausakte.classification.application.StapelPruefen.ZUSAMMEN.length()));
                try {
                    stapel.zusammenfuehren(java.util.List.of(davor, k.dokument()));
                } catch (IllegalStateException e) {
                    weiter.addFlashAttribute("meldung", e.getMessage());
                    return "redirect:/klaerungen";
                }
                // meist verschwindet die Frage mit dem zusammengeführten Foto; sonst (schon zusammen) als beantwortet markieren
                klaerungen.finde(k.id()).ifPresent(offen -> klaerungen.speichern(offen.beantwortet(
                        new de.hausakte.classification.application.Klaerung.Antwort(art, null, benutzer.getName(), java.time.Instant.now()))));
                weiter.addFlashAttribute("meldung", "Zusammengeführt – das Dokument wird jetzt mit allen Seiten neu gelesen.");
            }
            return "redirect:/klaerungen";
        }
        erkennen.beantworten(UUID.fromString(id), art, leer(person) ? null : PersonId.aus(person), benutzer.getName());
        weiter.addFlashAttribute("meldung", "Danke – eingeordnet. Das merke ich mir.");
        return "redirect:/klaerungen";
    }

    /** „Passt so“ auf der Detailseite eines Dokuments mit Status „bitte bestätigen“. */
    @PostMapping("/dokumente/{id}/bestaetigen")
    @Transactional
    String bestaetigen(@PathVariable String id, RedirectAttributes weiter) {
        var d = ablage.finde(DokumentId.aus(id)).orElseThrow();
        erkennen.bestaetigen(d.id(), d.art() == null ? "sonstiges" : d.art(), d.personen().stream().findFirst().orElse(null));
        weiter.addFlashAttribute("meldung", "Bestätigt – danke.");
        return "redirect:/dokumente/" + id;
    }

    private static boolean leer(String s) {
        return s == null || s.isBlank();
    }

}
