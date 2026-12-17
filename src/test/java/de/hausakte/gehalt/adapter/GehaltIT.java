package de.hausakte.gehalt.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.Werkzeuge;
import de.hausakte.archive.DokumentId;
import de.hausakte.gehalt.application.GehaltRepository;
import de.hausakte.jobs.application.Abarbeitung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

class GehaltIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Abarbeitung abarbeitung;
    @Autowired GehaltRepository abrechnungen;

    @Test
    void hochgeladene_abrechnung_wird_ausgelesen_geprueft_und_exportiert() throws Exception {
        var bild = Werkzeuge.textbild(Werkzeuge.ordner("gehalt").resolve("abrechnung.png"),
                "Lohn- und Gehaltsabrechnung 03.2026", "Muster Wachdienst GmbH",
                "2000 Zeitlohn 100,00 17,91 1.791,00", "2301 Zuschlag 10% 10,00 17,91 10,000 17,91",
                "GESAMTBRUTTO: 1.808,91", "Lohnsteuer 100,00", "KV-Beitrag AN 150,00", "RV-Beitrag AN 168,00",
                "AV-Beitrag AN 23,00", "PV-Beitrag AN 31,00", "Summe gesetzlicher Abzüge -472,00",
                "NETTOVERDIENST: 1.336,91", "ZAHLBETRAG: 1.336,91");
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "abrechnung.png", "image/png",
                Files.readAllBytes(bild))).param("erzwingen", "true").with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        DokumentId id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));

        Instant ende = Instant.now().plus(Duration.ofMinutes(5));
        while (abrechnungen.finde(id).isEmpty() && Instant.now().isBefore(ende)) {
            if (!abarbeitung.einenBearbeiten()) Thread.sleep(200);
        }

        var a = abrechnungen.finde(id).orElseThrow();
        assertThat(a.monat()).isEqualTo(YearMonth.of(2026, 3));
        assertThat(a.positionen()).hasSize(2);
        mvc.perform(get("/gehalt").with(user("daniel"))).andExpect(content().string(containsString("03.2026")));
        mvc.perform(get("/gehalt/" + id).with(user("daniel"))).andExpect(content().string(containsString("Zeitlohn")));
        String csv = new String(mvc.perform(get("/gehalt/csv").with(user("daniel"))).andReturn().getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        assertThat(csv).contains("03.2026;Muster Wachdienst GmbH");
    }

    @Test
    void fehlende_monate_zwischen_den_abrechnungen() {
        assertThat(GehaltController.fehlendeMonate(Set.of(YearMonth.of(2026, 1), YearMonth.of(2026, 4))))
                .containsExactly("02.2026", "03.2026");
    }

    @Test
    void vor_2026_wird_nicht_nachgefragt() {
        assertThat(GehaltController.fehlendeMonate(Set.of(YearMonth.of(2015, 6), YearMonth.of(2025, 7), YearMonth.of(2026, 3))))
                .containsExactly("01.2026", "02.2026");
        assertThat(GehaltController.fehlendeMonate(Set.of(YearMonth.of(2016, 1), YearMonth.of(2019, 12)))).isEmpty();
    }
}
