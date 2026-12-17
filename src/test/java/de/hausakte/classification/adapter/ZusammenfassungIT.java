package de.hausakte.classification.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.classification.application.Zusammenfasser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ZusammenfassungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Test
    void zusammenfassung_wird_angezeigt_und_kann_neu_angefordert_werden() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "Zusammenfassungstest.jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        var id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));

        mvc.perform(get("/zusammenfassung/dokument/" + id).with(user("daniel"))).andExpect(content().string(containsString("Zusammenfassen")));

        ZusammenfassungController.speichern(jdbc, id.wert(),
                new Zusammenfasser.Zusammenfassung("Die Stadtwerke rechnen ab.", List.of("Guthaben 112,40 €", "Abschlag 78 €")));
        mvc.perform(get("/zusammenfassung/dokument/" + id).with(user("daniel"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Die Stadtwerke rechnen ab.")))
                .andExpect(content().string(containsString("Guthaben 112,40 €")));

        mvc.perform(post("/zusammenfassung/dokument/" + id).with(user("daniel")).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/zusammenfassung/dokument/" + id).with(user("daniel"))).andExpect(content().string(containsString("wird erstellt")));
    }
}
