package de.hausakte.dubletten.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.dubletten.application.DublettenPruefen;
import de.hausakte.dubletten.application.DublettenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DublettenIT extends IntegrationsTest {

    static final String TEXT = "Kfz-Versicherung Beitragsrechnung Versicherungsnummer 998877 Herrn Daniel Mustermann Musterweg 5 "
            + "Sehr geehrter Herr Mustermann, für Ihr Fahrzeug mit dem Kennzeichen XX-YY 123 berechnen wir für den Zeitraum "
            + "01.01.2027 bis 31.12.2027 einen Beitrag von 456,78 Euro. Der Betrag wird am 01.01.2027 abgebucht. "
            + "Bei Fragen erreichen Sie uns telefonisch. Mit freundlichen Grüßen Ihre Testversicherung";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired DublettenPruefen pruefen;
    @Autowired DublettenRepository repository;

    DokumentId mitText(String name, String text) throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", name + ".jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        var id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        jdbc.sql("update dokument set text = :t where id = :id").param("t", text).param("id", id.wert()).update();
        return id;
    }

    @Test
    void zweiter_scan_wird_erkannt_angezeigt_und_kann_verworfen_werden() throws Exception {
        var erster = mitText("Kfz-Erstscan", TEXT);
        var zweiter = mitText("Kfz-Zweitscan", TEXT.replace("Musterweg", "Musterwea").replace("Fragen", "Fraqen"));

        pruefen.bearbeite(zweiter.wert());
        pruefen.bearbeite(erster.wert()); // umgekehrt: nicht doppelt

        var paare = repository.offeneFuer(zweiter.wert());
        assertThat(paare).singleElement().satisfies(p -> {
            assertThat(p.neuer()).isEqualTo(zweiter.wert());
            assertThat(p.aelter()).isEqualTo(erster.wert());
        });
        mvc.perform(get("/dubletten").with(user("daniel"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Kfz-Zweitscan")));
        mvc.perform(get("/dubletten/dokument/" + erster).with(user("daniel")))
                .andExpect(content().string(containsString("Kfz-Zweitscan")));

        mvc.perform(post("/dubletten/" + paare.getFirst().id() + "/keine").with(user("daniel")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        pruefen.bearbeite(zweiter.wert());
        assertThat(repository.offeneFuer(zweiter.wert())).as("„keine Dublette“ bleibt gemerkt").isEmpty();
    }
}
