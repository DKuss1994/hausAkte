package de.hausakte.archive.adapter;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.identity.Personen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrdnerIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablagestruktur struktur;
    @Autowired Ablage ablage;
    @Autowired Personen personen;

    DokumentId hochladen() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung").file(new MockMultipartFile("datei", "brief.jpg", "image/jpeg",
                        ErfassungUndVerwaltungIT.einzigartigesJpg())).with(user("daniel")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        return DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
    }

    String pfad(DokumentId id) {
        return struktur.baum().pfad(ablage.finde(id).orElseThrow().ordner());
    }

    String personId(String name) {
        return personen.alle().stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow().id().toString();
    }

    @Test
    void grundstruktur_ist_beim_ersten_start_angelegt() throws Exception {
        var baum = struktur.baum();
        assertThat(baum.alle()).extracting(o -> baum.pfad(o.id()))
                .contains("Daniel Test / Arbeit", "Mia Test / Gesundheit", "Haushalt / Wohnen", "Haushalt / Versicherungen");
        mvc.perform(get("/ordner").with(user("daniel")))
                .andExpect(content().string(containsString("Daniel Test")))
                .andExpect(content().string(containsString("Haushalt")));
    }

    @Test
    void einordnen_nach_dokumentart_legt_fehlende_ordner_an() throws Exception {
        DokumentId id = hochladen();
        mvc.perform(post("/dokumente/" + id + "/einordnen").with(user("daniel")).with(csrf())
                        .param("art", "gehaltsabrechnung").param("person", personId("Daniel Test")))
                .andExpect(flash().attribute("meldung", containsString("Gehaltsabrechnungen")));

        int jahr = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).getYear();
        assertThat(pfad(id)).isEqualTo("Daniel Test / Arbeit / Gehaltsabrechnungen / " + jahr);
        assertThat(ablage.finde(id).orElseThrow().art()).isEqualTo("gehaltsabrechnung");
        mvc.perform(get("/dokumente/" + id).with(user("daniel")))
                .andExpect(content().string(containsString("Gehaltsabrechnung")));
    }

    @Test
    void haushaltsdokument_landet_unter_haushalt_auch_ohne_person() throws Exception {
        DokumentId id = hochladen();
        mvc.perform(post("/dokumente/" + id + "/einordnen").with(user("daniel")).with(csrf()).param("art", "versicherung"));
        assertThat(pfad(id)).isEqualTo("Haushalt / Versicherungen");
    }

    @Test
    void werbung_wird_nicht_abgelegt_sondern_kann_weg() throws Exception {
        DokumentId id = hochladen();
        mvc.perform(post("/dokumente/" + id + "/einordnen").with(user("daniel")).with(csrf()).param("art", "werbung"));

        var d = ablage.finde(id).orElseThrow();
        assertThat(d.kannWeg()).isTrue();
        assertThat(d.ordner()).isNull();
        mvc.perform(get("/kann-weg").with(user("daniel"))).andExpect(content().string(containsString("brief")));
    }

    @Test
    void ordner_anlegen_umbenennen_verschieben_und_loeschen() throws Exception {
        String haushalt = struktur.baum().kinder(null).stream().filter(o -> o.name().equals("Haushalt")).findFirst().orElseThrow().id().toString();
        String antwort = mvc.perform(post("/ordner/neu").with(user("daniel")).with(csrf())
                .param("elternteil", haushalt).param("name", "Garten")).andReturn().getResponse().getRedirectedUrl();
        String garten = antwort.substring(antwort.lastIndexOf('/') + 1);

        mvc.perform(post("/ordner/neu").with(user("daniel")).with(csrf()).param("elternteil", haushalt).param("name", "garten"))
                .andExpect(flash().attribute("fehler", "Den Ordner „garten“ gibt es hier schon."));
        mvc.perform(post("/ordner/" + garten + "/umbenennen").with(user("daniel")).with(csrf()).param("name", "Garten & Balkon"));
        mvc.perform(post("/ordner/" + garten + "/verschieben").with(user("daniel")).with(csrf()).param("ziel", ""));
        assertThat(struktur.baum().pfad(de.hausakte.archive.OrdnerId.aus(garten))).isEqualTo("Garten & Balkon");

        mvc.perform(post("/ordner/" + garten + "/loeschen").with(user("daniel")).with(csrf()))
                .andExpect(flash().attribute("meldung", "Ordner gelöscht."));
        assertThat(struktur.baum().finde(de.hausakte.archive.OrdnerId.aus(garten))).isEmpty();
    }

    @Test
    void ordner_mit_dokumenten_laesst_sich_nicht_loeschen() throws Exception {
        DokumentId id = hochladen();
        mvc.perform(post("/dokumente/" + id + "/einordnen").with(user("daniel")).with(csrf()).param("art", "auto"));
        String auto = ablage.finde(id).orElseThrow().ordner().toString();

        mvc.perform(post("/ordner/" + auto + "/loeschen").with(user("daniel")).with(csrf()))
                .andExpect(flash().attribute("fehler", containsString("enthält noch 1 Dokumente")));
        mvc.perform(get("/ordner/" + auto).with(user("daniel"))).andExpect(content().string(containsString("brief")));
    }

    @Test
    void dokument_loeschen_entfernt_auch_die_dateien() throws Exception {
        DokumentId id = hochladen();
        var original = DATEN.resolve(ablage.finde(id).orElseThrow().originale().getFirst().pfad());
        assertThat(original).exists();

        mvc.perform(post("/dokumente/" + id + "/loeschen").with(user("daniel")).with(csrf())).andExpect(status().is3xxRedirection());

        assertThat(ablage.finde(id)).isEmpty();
        assertThat(Files.exists(original)).isFalse();
    }

    @Test
    void dokumentarten_lassen_sich_als_yaml_bearbeiten_und_fehler_aendern_nichts() throws Exception {
        mvc.perform(get("/dokumentarten").with(user("daniel")))
                .andExpect(content().string(containsString("Gehaltsabrechnung")));

        mvc.perform(post("/dokumentarten").with(user("daniel")).with(csrf()).param("yaml", "- schluessel: Kaputt Kaputt\n  name: x"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ungültiger Schlüssel")));
        mvc.perform(get("/dokumentarten").with(user("daniel"))).andExpect(content().string(containsString("Bundeswehr")));
    }
}
