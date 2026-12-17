package de.hausakte.fristen.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.fristen.application.FristRepository;
import de.hausakte.fristen.application.FristenErkennen;
import de.hausakte.fristen.domain.Fristart;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FristenIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired FristenErkennen erkennen;
    @Autowired FristRepository fristen;

    @Test
    void frist_wird_erkannt_angezeigt_exportiert_und_abgehakt() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "Fristtest.jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        var id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        int jahr = LocalDate.now().getYear() + 1;
        jdbc.sql("update dokument set text = :t where id = :id").param("t", "Rechnung 4711. Zahlbar bis 08.01." + jahr + " ohne Abzug.")
                .param("id", id.wert()).update();

        erkennen.bearbeite(id.wert());
        erkennen.bearbeite(id.wert()); // zweimal → nicht doppelt

        var gefunden = fristen.fuerDokument(id);
        assertThat(gefunden).singleElement().satisfies(f -> {
            assertThat(f.frist().art()).isEqualTo(Fristart.ZAHLUNG);
            assertThat(f.frist().datum()).isEqualTo(LocalDate.of(jahr, 1, 8));
        });
        mvc.perform(get("/fristen").with(user("daniel"))).andExpect(status().isOk()).andExpect(content().string(containsString("08.01." + jahr)));
        mvc.perform(get("/fristen/dokument/" + id).with(user("daniel"))).andExpect(content().string(containsString("Zahlbar bis")));
        mvc.perform(get("/fristen.ics").with(user("daniel"))).andExpect(content().string(containsString("DTSTART;VALUE=DATE:" + jahr + "0108")));
        mvc.perform(get("/").with(user("daniel"))).andExpect(content().string(containsString("Nächste Fristen")));

        mvc.perform(post("/fristen/dokument/" + id).param("datum", jahr + "-02-01").param("art", "FRIST").param("text", "Widerspruch")
                .with(user("daniel")).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/fristen/" + gefunden.getFirst().id() + "/erledigt").with(user("daniel")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        erkennen.bearbeite(id.wert()); // erneut erkennen: erledigte und manuelle bleiben, nichts doppelt
        var danach = fristen.fuerDokument(id);
        assertThat(danach).hasSize(2);
        assertThat(danach).filteredOn(FristRepository.Gespeichert::erledigt).hasSize(1);
        assertThat(danach).filteredOn(FristRepository.Gespeichert::manuell).hasSize(1);
    }
}
