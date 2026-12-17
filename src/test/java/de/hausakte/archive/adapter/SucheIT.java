package de.hausakte.archive.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.archive.VerarbeitungsErgebnis;
import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Suchanfrage;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

class SucheIT extends IntegrationsTest {

    @Autowired AblageDienst ablage;
    @Autowired Ablagestruktur struktur;
    @Autowired DokumentSuche suche;
    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;

    final LocalDate heute = LocalDate.of(2026, 12, 15);

    DokumentId dokument(String titel, String text) {
        var id = DokumentId.neu();
        ablage.anlegen(new NeuesDokument(id, titel, Set.of(), Instant.now(), "daniel", List.of(new OriginalDatei(1, "x.jpg",
                Dateiformat.JPG, 1, Pruefsumme.von(UUID.randomUUID().toString().getBytes()), "originals/" + id + "-1.jpg"))));
        ablage.verarbeitungBegonnen(id);
        ablage.verarbeitungAbgeschlossen(id, new VerarbeitungsErgebnis(text, null, null, List.of(), 90));
        return id;
    }

    List<DokumentId> finde(String q, String art, String von, String bis) {
        return suche.suche(Suchanfrage.aus(q, "", "", art, von, bis, "", "", heute), List.of(), 100).stream()
                .map(DokumentSuche.Treffer::id).toList();
    }

    @Test
    void deutsche_wortformen_werden_gefunden() {
        var id = dokument("Brief Zylinderkopf", "Ihre Zylinderkopfabrechnung für den Monat Februar");
        assertThat(finde("Zylinderkopfabrechnungen", "", "", "")).contains(id);
    }

    @Test
    void tippfehler_werden_toleriert() {
        var id = dokument("Schreiben", "Wohngeldbescheid der Stadt Quakenbrück");
        assertThat(finde("Wohngeldbeschied", "", "", "")).contains(id);
    }

    @Test
    void filter_nach_art_und_dokumentdatum() {
        var alt = dokument("Kfz-Steuerbescheid Xylofon", "Kfz-Steuer Xylofon");
        var neu = dokument("Kfz-Steuerbescheid Xylofon neu", "Kfz-Steuer Xylofon");
        struktur.einsortieren(alt, "auto", "Haushalt/Suchtest", Set.of(), null, null, LocalDate.of(2024, 5, 1));
        struktur.einsortieren(neu, "auto", "Haushalt/Suchtest", Set.of(), null, null, LocalDate.of(2026, 5, 1));

        assertThat(finde("Xylofon", "auto", "2026-01-01", "2026-12-31")).containsExactly(neu);
        assertThat(finde("Xylofon", "rechnung", "", "")).isEmpty();
    }

    @Test
    void treffer_sind_hervorgehoben_und_html_im_text_ist_entschaerft() throws Exception {
        dokument("Werbung Quittenbaum", "Angebot Quittenbaum <script>alert('x')</script>");
        mvc.perform(get("/suche").param("q", "Quittenbaum").with(user("daniel")))
                .andExpect(content().string(containsString("<mark>Quittenbaum</mark>")))
                .andExpect(content().string(not(containsString("<script>alert"))));
    }

    @Test
    void antwort_unter_einer_sekunde_bei_dreitausend_dokumenten() {
        jdbc.sql("""
                insert into dokument (id, titel, status, erfasst_am, erfasst_von, text)
                select gen_random_uuid(), 'Massendokument ' || g, 'FERTIG', now(), 'test',
                       'Rechnung Nummer ' || g || ' Stadtwerke Strom Abschlag Zählerstand Kundennummer ' || (g * 7) ||
                       ' Mit freundlichen Grüßen Ihre Stadtwerke Musterstadt ' || md5(g::text)
                from generate_series(1, 3000) g""").update();
        try {
            var ziel = dokument("Gesuchtes Schreiben", "Vertragskündigung Fitnessstudio Pumpwerk");
            finde("Aufwärmen", "", "", "");

            long start = System.nanoTime();
            var treffer = finde("Pumpwerk Kündigung", "", "", "");
            long ms = (System.nanoTime() - start) / 1_000_000;

            assertThat(treffer).contains(ziel);
            assertThat(ms).as("Antwortzeit in ms").isLessThan(1000);
        } finally {
            jdbc.sql("delete from dokument where titel like 'Massendokument %'").update(); // andere Tests nicht stören
        }
    }
}
