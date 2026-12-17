package de.hausakte.archive.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.Ablagestruktur;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Set;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SteuerUndAufbewahrungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablagestruktur struktur;
    @Autowired JdbcClient jdbc;

    DokumentId hochladen(String name) throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name + ".jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        return DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
    }

    @Test
    void steuermappe_nimmt_das_jahr_aus_dem_text_und_liefert_ein_zip() throws Exception {
        var lstb = hochladen("Lohnsteuerbescheinigung-Test");
        struktur.einsortieren(lstb, "lohnsteuerbescheinigung", "Steuertest/2025", Set.of(), null, null, LocalDate.of(2023, 2, 20));
        jdbc.sql("update dokument set text = 'Ausdruck der elektronischen Lohnsteuerbescheinigung für 2022' where id = :id")
                .param("id", lstb.wert()).update();
        var plan = hochladen("Dienstplan-Steuertest");
        struktur.einsortieren(plan, "dienstplan", "Steuertest/Plan", Set.of(), null, null, LocalDate.of(2022, 3, 1));

        mvc.perform(get("/steuer").param("jahr", "2022").with(user("daniel"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Lohnsteuerbescheinigung-Test")))
                .andExpect(content().string(not(containsString("Dienstplan-Steuertest"))));

        var async = mvc.perform(get("/steuer/2022.zip").with(user("daniel"))).andExpect(request().asyncStarted()).andReturn();
        byte[] zip = mvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var eintraege = new ArrayList<String>();
        String uebersicht = "";
        try (var z = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (var e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                eintraege.add(e.getName());
                if (e.getName().equals("Übersicht.csv")) uebersicht = new String(z.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        assertThat(eintraege).anyMatch(n -> n.startsWith("Ohne Person/Lohnsteuerbescheinigung/2023-02-20 Lohnsteuerbescheinigung-Test"));
        assertThat(uebersicht).contains("Lohnsteuerbescheinigung-Test");

        mvc.perform(get("/aufbewahrung").with(user("daniel"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Dienstplan-Steuertest")))
                .andExpect(content().string(containsString("31.12.2024")));
    }
}
