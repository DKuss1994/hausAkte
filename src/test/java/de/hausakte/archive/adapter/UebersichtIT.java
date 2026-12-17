package de.hausakte.archive.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.Ablagestruktur;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UebersichtIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablagestruktur struktur;

    @Test
    void baum_in_drei_sichten_und_inventarliste() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "Inventartest.jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        var id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        struktur.einsortieren(id, "bank", "Haushalt/Inventartest", Set.of(), null, null, LocalDate.of(2026, 7, 1));

        for (String sicht : new String[]{"ordner", "art", "zeit"}) {
            mvc.perform(get("/uebersicht").param("sicht", sicht).with(user("daniel")))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Inventartest")));
        }
        mvc.perform(get("/uebersicht").param("sicht", "zeit").with(user("daniel"))).andExpect(content().string(containsString("Juli")));
        String csv = new String(mvc.perform(get("/uebersicht.csv").with(user("daniel"))).andReturn().getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        assertThat(csv).contains("pfad;titel;dokumentart;person;datum").contains("Haushalt / Inventartest;Inventartest;Bank & Konto;;01.07.2026");
        mvc.perform(get("/uebersicht.md").with(user("daniel"))).andExpect(content().string(containsString("# hausAkte – Inventar")));
    }
}
