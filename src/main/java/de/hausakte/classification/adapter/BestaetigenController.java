package de.hausakte.classification.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.classification.application.DokumentErkennen;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Automatisch eingeordnete Dokumente („bitte bestätigen“) zum schnellen Durchsehen: gruppiert nach Art und Person,
 * jedes einzeln oder eine ganze Gruppe mit einem Klick bestätigen, sonst direkt umordnen. Jede Bestätigung wird gelernt.
 */
@Controller
class BestaetigenController {

    record Eintrag(String id, String titel, String kurz, String datum, String pfad, boolean hatVorschau, String art, String person) {
    }

    record Gruppe(String art, String artName, String person, String personName, List<Eintrag> eintraege) {
    }

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Hauptperson = Person des nächsten Ordners nach oben; der Pfad wird aus den Ordnernamen zusammengesetzt. */
    private static final String UNBESTAETIGT = """
            with recursive auf(start, id, elternteil, name, person_id, tiefe) as (
                select o.id, o.id, o.elternteil, o.name, o.person_id, 0 from ordner o
                union all
                select a.start, p.id, p.elternteil, p.name, p.person_id, a.tiefe + 1 from auf a join ordner p on p.id = a.elternteil),
            pfade as (
                select start, string_agg(name, ' / ' order by tiefe desc) as pfad,
                       (array_agg(person_id order by tiefe) filter (where person_id is not null))[1] as person_id
                from auf group by start)
            select d.id, d.titel, d.art, d.datum, d.vorschau_pfad is not null as vorschau, z.kurz, p.pfad,
                   coalesce(p.person_id, (select dp.person_id from dokument_person dp where dp.dokument_id = d.id limit 1)) as person_id
            from dokument d
                     left join pfade p on p.start = d.ordner_id
                     left join zusammenfassung z on z.dokument_id = d.id
            where d.status = 'BITTE_BESTAETIGEN' and d.art is not null
            order by d.art, d.datum desc nulls last, d.erfasst_am desc""";

    private final JdbcClient jdbc;
    private final DokumentErkennen erkennen;
    private final Dokumentartenkatalog arten;
    private final Personen personen;

    BestaetigenController(JdbcClient jdbc, DokumentErkennen erkennen, Dokumentartenkatalog arten, Personen personen) {
        this.jdbc = jdbc;
        this.erkennen = erkennen;
        this.arten = arten;
        this.personen = personen;
    }

    List<Eintrag> unbestaetigt() {
        return jdbc.sql(UNBESTAETIGT).query((rs, i) -> {
            LocalDate datum = rs.getObject("datum", LocalDate.class);
            UUID person = rs.getObject("person_id", UUID.class);
            String kurz = rs.getString("kurz");
            return new Eintrag(rs.getString("id"), rs.getString("titel"), kurz, datum == null ? "" : DATUM.format(datum),
                    rs.getString("pfad"), rs.getBoolean("vorschau"), rs.getString("art"), person == null ? "" : person.toString());
        }).list();
    }

    @GetMapping("/bestaetigen")
    String liste(Model model) {
        Map<String, String> artNamen = arten.alle().stream().collect(Collectors.toMap(Dokumentart::schluessel, Dokumentart::name));
        Map<String, String> namen = personen.alle().stream().collect(Collectors.toMap(p -> p.id().toString(), PersonAnsicht::name));
        Map<List<String>, List<Eintrag>> gruppen = new LinkedHashMap<>();
        for (Eintrag e : unbestaetigt()) gruppen.computeIfAbsent(List.of(e.art(), e.person()), k -> new java.util.ArrayList<>()).add(e);
        model.addAttribute("gruppen", gruppen.entrySet().stream()
                .map(g -> new Gruppe(g.getKey().get(0), artNamen.getOrDefault(g.getKey().get(0), g.getKey().get(0)), g.getKey().get(1),
                        namen.getOrDefault(g.getKey().get(1), "ohne Person"), g.getValue()))
                .sorted(java.util.Comparator.comparing(Gruppe::artName).thenComparing(Gruppe::personName)).toList());
        model.addAttribute("anzahl", gruppen.values().stream().mapToInt(List::size).sum());
        model.addAttribute("arten", arten.alle());
        model.addAttribute("personen", personen.alle());
        return "bestaetigen";
    }

    /** Ein Dokument: so bestätigen, wie es ist, oder mit anderer Art/Person umordnen. */
    @PostMapping("/bestaetigen/{id}")
    @Transactional
    String bestaetigen(@PathVariable String id, @RequestParam String art, @RequestParam(required = false) String person,
                       RedirectAttributes weiter) {
        erkennen.bestaetigen(DokumentId.aus(id), art, person == null || person.isBlank() ? null : PersonId.aus(person));
        weiter.addFlashAttribute("meldung", "Bestätigt – danke, das merke ich mir.");
        return "redirect:/bestaetigen";
    }

    /** Eine ganze Gruppe (gleiche Art und Person) auf einmal bestätigen. */
    @PostMapping("/bestaetigen/gruppe")
    @Transactional
    String gruppe(@RequestParam List<String> ids, RedirectAttributes weiter) {
        Map<String, Eintrag> offen = unbestaetigt().stream().collect(Collectors.toMap(Eintrag::id, e -> e));
        int n = 0;
        for (String id : ids) {
            Eintrag e = offen.get(id);
            if (e == null) continue; // inzwischen schon bestätigt oder umgeordnet
            erkennen.bestaetigen(DokumentId.aus(id), e.art(), e.person().isBlank() ? null : PersonId.aus(e.person()));
            n++;
        }
        weiter.addFlashAttribute("meldung", n == 1 ? "1 Dokument bestätigt." : n + " Dokumente bestätigt.");
        return "redirect:/bestaetigen";
    }
}
