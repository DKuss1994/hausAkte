package de.hausakte.gehalt.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.gehalt.application.GehaltAuswertung;
import de.hausakte.gehalt.application.GehaltRepository;
import de.hausakte.gehalt.domain.Geldbetrag;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;

class GehaltKorrekturIT extends IntegrationsTest {

    static final String VERLESEN = """
            Lohn- und Gehaltsabrechnung 02.2026
            Beispiel Sicherheit GmbH 01.01.1990 02.01.2024 777
            2000 Zeitlohn 46,00 17,91 823,86 * * *
            2010 Urlaubsentgelt 33,16 17,91 593,90 * * *
            2013 Entgeltfortzahlung Lohnsatz 38,40 17,91 687,74 * * *
            2301 Zuschlag 10% st/svfrei 10,00 17,91 10,000 17,91 *
            2307 Zuschlag 50% st/svfrei 9,80 17,91 50,000 65,07 *
            2603 Zeitlohn 9,00 19,54 175,86 * * *
            GESAMTBRUTTO: 2.384,34 4.956,59
            Lohnsteuer 147,16 315,07
            KV-Beitrag AN 197,22 403,29
            RV-Beitrag AN 212,17 433,85
            AV-Beitrag AN 29,66 60,65
            PV-Beitrag AN 41,06 83,97
            Summe gesetzlicher Abzüge -627,27
            NETTOVERDIENST: 1.757,07 3.659,76
            ZAHLBETRAG: 1.757,07
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired GehaltAuswertung auswertung;
    @Autowired GehaltRepository abrechnungen;

    @Test
    void korrektur_wird_uebernommen_bleibt_beim_neu_auslesen_und_laesst_sich_verwerfen() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "Korrekturtest.jpg", "image/jpeg",
                ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf())).andReturn().getResponse().getContentAsString();
        var id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        jdbc.sql("update dokument set text = :t where id = :id").param("t", VERLESEN).param("id", id.wert()).update();
        auswertung.bearbeite(id.wert());
        assertThat(abrechnungen.finde(id).orElseThrow().istSicher()).isFalse();
        mvc.perform(get("/gehalt/" + id).with(user("daniel"))).andExpect(content().string(containsString("Werte vom Papier korrigieren")));

        mvc.perform(post("/gehalt/" + id + "/korrektur").param("betrag.4", "zwölf").with(user("daniel")).with(csrf()))
                .andExpect(flash().attribute("fehler", containsString("zwölf")));
        mvc.perform(post("/gehalt/" + id + "/korrektur").param("stunden.4", "9,50").param("betrag.4", "85,07").param("netto", "").with(user("daniel")).with(csrf()))
                .andExpect(flash().attribute("meldung", containsString("stimmt alles")));
        assertThat(abrechnungen.finde(id).orElseThrow().istSicher()).isTrue();

        auswertung.bearbeite(id.wert()); // neu auslesen: Korrektur bleibt
        assertThat(abrechnungen.finde(id).orElseThrow().positionen().get(4).betrag()).isEqualTo(Geldbetrag.aus("85,07"));

        mvc.perform(post("/gehalt/" + id + "/korrektur/verwerfen").with(user("daniel")).with(csrf()));
        assertThat(abrechnungen.korrektur(id)).isEmpty();
        auswertung.bearbeite(id.wert());
        assertThat(abrechnungen.finde(id).orElseThrow().istSicher()).isFalse();
    }
}
