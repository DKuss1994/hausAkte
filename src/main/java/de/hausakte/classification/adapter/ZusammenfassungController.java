package de.hausakte.classification.adapter;

import de.hausakte.classification.application.Zusammenfasser;
import de.hausakte.classification.application.ZusammenfassungErstellen;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.UUID;

/** Zusammenfassung eines Dokuments: Baustein für die Detailseite und „neu zusammenfassen“. */
@Controller
class ZusammenfassungController {

    private final JdbcClient jdbc;
    private final Warteschlange warteschlange;

    ZusammenfassungController(JdbcClient jdbc, Warteschlange warteschlange) {
        this.jdbc = jdbc;
        this.warteschlange = warteschlange;
    }

    static void speichern(JdbcClient jdbc, UUID dokument, Zusammenfasser.Zusammenfassung z) {
        jdbc.sql("""
                        insert into zusammenfassung (dokument_id, kurz, punkte) values (:d, :kurz, :punkte)
                        on conflict (dokument_id) do update set kurz = excluded.kurz, punkte = excluded.punkte, erstellt_am = now()""")
                .param("d", dokument).param("kurz", z.kurz())
                .param("punkte", String.join("\n", z.punkte().stream().map(p -> p.replace('\n', ' ')).toList())).update();
    }

    @GetMapping("/zusammenfassung/dokument/{id}")
    String fuerDokument(@PathVariable UUID id, Model model) {
        var z = jdbc.sql("select kurz, punkte from zusammenfassung where dokument_id = :d").param("d", id)
                .query((rs, i) -> new Zusammenfasser.Zusammenfassung(rs.getString(1),
                        Arrays.stream(rs.getString(2).split("\n")).filter(s -> !s.isBlank()).toList()))
                .optional();
        boolean laeuft = jdbc.sql("select count(*) from job where schritt = :s and dokument_id = :d and status in ('WARTET', 'LAEUFT')")
                .param("s", ZusammenfassungErstellen.SCHRITT).param("d", id).query(Integer.class).single() > 0;
        model.addAttribute("dokumentId", id);
        model.addAttribute("zusammenfassung", z.orElse(null));
        model.addAttribute("laeuft", laeuft);
        return "zusammenfassung :: baustein";
    }

    @PostMapping("/zusammenfassung/dokument/{id}")
    String neu(@PathVariable UUID id, RedirectAttributes weiter) {
        warteschlange.einreihen(ZusammenfassungErstellen.SCHRITT, id, Prioritaet.NEU);
        weiter.addFlashAttribute("meldung", "Die Zusammenfassung wird im Hintergrund erstellt – das dauert etwa eine Minute.");
        return "redirect:/dokumente/" + id;
    }
}
