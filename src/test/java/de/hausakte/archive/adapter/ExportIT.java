package de.hausakte.archive.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.Ablagestruktur;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExportIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablagestruktur struktur;

    DokumentId hochladen(String name) throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name + ".jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        return DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
    }

    List<String> zipEintraege(RequestBuilder anfrage) throws Exception {
        var async = mvc.perform(anfrage).andReturn();
        byte[] zip = mvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var namen = new ArrayList<String>();
        try (var z = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (var e = z.getNextEntry(); e != null; e = z.getNextEntry()) namen.add(e.getName());
        }
        return namen;
    }

    @Test
    void ordner_mit_unterordnern_als_zip() throws Exception {
        var a = hochladen("Exporttest-Oben");
        var b = hochladen("Exporttest-Unten");
        struktur.einsortieren(a, "bank", "Exporttest/Konto", Set.of(), null, null, LocalDate.of(2026, 1, 2));
        struktur.einsortieren(b, "bank", "Exporttest/Konto/2026", Set.of(), null, null, LocalDate.of(2026, 3, 4));
        var konto = struktur.baum().alle().stream().filter(o -> o.name().equals("Konto")).findFirst().orElseThrow();

        assertThat(zipEintraege(get("/ordner/" + konto.id() + ".zip").with(user("daniel"))))
                .contains("Konto/2026-01-02 Exporttest-Oben.jpg", "Konto/2026/2026-03-04 Exporttest-Unten.jpg", "Übersicht.csv");
    }

    @Test
    void suchtreffer_als_zip_und_suche_speichern() throws Exception {
        var d = hochladen("Zipsuche-Beleg");
        struktur.einsortieren(d, "rechnung", "Zipsuche", Set.of(), null, null, LocalDate.of(2026, 5, 6));

        assertThat(zipEintraege(get("/suche.zip").param("q", "Zipsuche").with(user("daniel"))))
                .contains("Rechnung/2026-05-06 Zipsuche-Beleg.jpg");

        mvc.perform(post("/suche/speichern").param("name", "Meine Zipsuche").param("abfrage", "q=Zipsuche&evil=1")
                .with(user("daniel")).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/suche").with(user("daniel"))).andExpect(content().string(containsString("Meine Zipsuche")))
                .andExpect(content().string(containsString("/suche?q=Zipsuche")));
    }
}
