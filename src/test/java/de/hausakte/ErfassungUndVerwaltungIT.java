package de.hausakte;

import de.hausakte.archive.Ablage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ende-zu-Ende über die Weboberfläche: Upload, Liste, Dubletten, Benutzer und Personen. */
public class ErfassungUndVerwaltungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;

    public static byte[] einzigartigesJpg() {
        byte[] kopf = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        byte[] rest = UUID.randomUUID().toString().getBytes();
        byte[] alles = new byte[kopf.length + rest.length];
        System.arraycopy(kopf, 0, alles, 0, kopf.length);
        System.arraycopy(rest, 0, alles, kopf.length, rest.length);
        return alles;
    }

    MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "application/octet-stream", inhalt);
    }

    @Test
    void hochgeladene_datei_wird_gespeichert_und_erscheint_als_wartend_in_der_liste() throws Exception {
        byte[] jpg = einzigartigesJpg();
        mvc.perform(multipart("/api/erfassung").file(datei("Dienstplan_Dezember.jpg", jpg))
                        .with(user("daniel")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].art").value("GESPEICHERT"))
                .andExpect(jsonPath("$[0].dokumentId").isNotEmpty());

        mvc.perform(get("/dokumente").with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dienstplan_Dezember")))
                .andExpect(content().string(containsString("wartet")));

        var gespeichert = ablage.neueste(50).stream().filter(d -> d.titel().equals("Dienstplan_Dezember")).findFirst().orElseThrow();
        var original = ablage.finde(gespeichert.id()).orElseThrow().originale().getFirst();
        assertThat(Files.readAllBytes(DATEN.resolve(original.pfad()))).isEqualTo(jpg);
    }

    @Test
    void dublette_wird_gemeldet_und_verweist_auf_das_vorhandene_dokument() throws Exception {
        byte[] jpg = einzigartigesJpg();
        mvc.perform(multipart("/api/erfassung").file(datei("a.jpg", jpg)).with(user("daniel")).with(csrf()));

        mvc.perform(multipart("/api/erfassung").file(datei("a-nochmal.jpg", jpg)).with(user("daniel")).with(csrf()))
                .andExpect(jsonPath("$[0].art").value("DUBLETTE"))
                .andExpect(jsonPath("$[0].meldung").value("Diese Datei ist schon gespeichert."))
                .andExpect(jsonPath("$[0].vorhandenesId").isNotEmpty());
    }

    @Test
    void textdatei_wird_mit_deutscher_meldung_abgelehnt() throws Exception {
        mvc.perform(multipart("/api/erfassung").file(datei("notiz.txt", "Hallo".getBytes())).with(user("daniel")).with(csrf()))
                .andExpect(jsonPath("$[0].art").value("ABGELEHNT"))
                .andExpect(jsonPath("$[0].meldung").value(containsString("nicht unterstützt")));
    }

    @Test
    void formular_ohne_javascript_nimmt_mehrere_dateien_an() throws Exception {
        mvc.perform(multipart("/hochladen")
                        .file(new MockMultipartFile("dateien", "eins.jpg", "image/jpeg", einzigartigesJpg()))
                        .file(new MockMultipartFile("dateien", "zwei.jpg", "image/jpeg", einzigartigesJpg()))
                        .with(user("daniel")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("eins.jpg")))
                .andExpect(content().string(containsString("zwei.jpg")));
    }

    @Test
    void original_kann_heruntergeladen_werden() throws Exception {
        byte[] jpg = einzigartigesJpg();
        var antwort = mvc.perform(multipart("/api/erfassung").file(datei("bild.jpg", jpg)).with(user("daniel")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        String id = antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/dokumente/" + id).with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("bild.jpg")));
        mvc.perform(get("/dokumente/" + id + "/original/1").with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(content().bytes(jpg));
    }

    @Test
    void admin_legt_konto_fuer_mia_an_und_sie_kann_sich_anmelden() throws Exception {
        String personId = personIdVon("Mia Test");
        mvc.perform(post("/benutzer").with(user("daniel").roles("ADMIN")).with(csrf())
                        .param("login", "mia").param("passwort", "mias-passwort")
                        .param("rolle", "MITGLIED").param("person", personId))
                .andExpect(status().is3xxRedirection());

        mvc.perform(formLogin().user("mia").password("mias-passwort")).andExpect(authenticated());
    }

    @Test
    void mitglied_darf_benutzerverwaltung_nicht_oeffnen() throws Exception {
        mvc.perform(get("/benutzer").with(user("mia").roles("MITGLIED"))).andExpect(status().isForbidden());
    }

    @Test
    void zu_kurzes_passwort_zeigt_fehlermeldung() throws Exception {
        mvc.perform(post("/benutzer").with(user("daniel").roles("ADMIN")).with(csrf())
                        .param("login", "emil").param("passwort", "kurz")
                        .param("rolle", "MITGLIED").param("person", personIdVon("Emil Test")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("mindestens 10 Zeichen")));
    }

    @Test
    void alle_sehen_alle_dokumente() throws Exception {
        mvc.perform(multipart("/api/erfassung").file(datei("Stromrechnung.jpg", einzigartigesJpg()))
                .with(user("daniel")).with(csrf()));

        mvc.perform(get("/dokumente").with(user("mia").roles("MITGLIED")))
                .andExpect(content().string(containsString("Stromrechnung")));
    }

    @Test
    void personen_anlegen_und_umbenennen() throws Exception {
        mvc.perform(post("/personen").with(user("mia")).with(csrf()).param("name", "Opa Test"))
                .andExpect(status().is3xxRedirection());
        String id = personIdVon("Opa Test");
        mvc.perform(post("/personen/" + id).with(user("mia")).with(csrf()).param("name", "Opa Heinz"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/personen").with(user("mia")))
                .andExpect(content().string(containsString("Opa Heinz")))
                .andExpect(content().string(not(containsString("Opa Test"))));
    }

    @Test
    void upload_seite_bietet_personen_zur_vorbelegung_an() throws Exception {
        mvc.perform(get("/hochladen").with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("automatisch erkennen")))
                .andExpect(content().string(containsString("Emil Test")));
    }

    private String personIdVon(String name) throws Exception {
        String seite = mvc.perform(get("/personen").with(user("daniel"))).andReturn().getResponse().getContentAsString();
        var treffer = java.util.regex.Pattern.compile("data-person-id=\"([^\"]+)\" data-person-name=\"" + name + "\"").matcher(seite);
        assertThat(treffer.find()).as("Person %s auf der Personenseite", name).isTrue();
        return treffer.group(1);
    }
}
