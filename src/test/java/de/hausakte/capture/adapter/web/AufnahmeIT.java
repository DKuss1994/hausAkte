package de.hausakte.capture.adapter.web;

import de.hausakte.ErfassungUndVerwaltungIT;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AufnahmeIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;

    static byte[] png(boolean mitText) throws Exception {
        var bild = new BufferedImage(900, 1200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        g.setColor(new Color(230, 230, 225));
        g.fillRect(0, 0, 900, 1200);
        if (mitText) {
            g.setColor(Color.BLACK);
            for (int y = 80; y < 1150; y += 30) g.drawString("Rechnung Nr. 4711 Betrag 12,34 EUR zahlbar bis 31.01.2027", 60, y);
        }
        g.dispose();
        var aus = new ByteArrayOutputStream();
        ImageIO.write(bild, "png", aus);
        return aus.toByteArray();
    }

    @Test
    void seite_bietet_die_rueckkamera_an() throws Exception {
        mvc.perform(get("/aufnehmen").with(user("mia")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("capture=\"environment\"")))
                .andExpect(content().string(containsString("/js/aufnehmen.js")));
    }

    @Test
    void ohne_anmeldung_gibt_es_keine_kamera() throws Exception {
        mvc.perform(get("/aufnehmen")).andExpect(status().is3xxRedirection());
    }

    @Test
    void pruefung_meldet_scharfes_foto_als_in_ordnung() throws Exception {
        mvc.perform(multipart("/api/aufnahme/pruefen").file(new MockMultipartFile("bild", "v.png", "image/png", png(true)))
                        .param("breite", "3000").param("hoehe", "4000").with(user("mia")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inOrdnung").value(true))
                .andExpect(jsonPath("$.hinweise").isEmpty());
    }

    @Test
    void pruefung_meldet_leeres_foto_als_unscharf() throws Exception {
        mvc.perform(multipart("/api/aufnahme/pruefen").file(new MockMultipartFile("bild", "v.png", "image/png", png(false)))
                        .param("breite", "3000").param("hoehe", "4000").with(user("mia")).with(csrf()))
                .andExpect(jsonPath("$.inOrdnung").value(false))
                .andExpect(jsonPath("$.hinweise[0]").value(containsString("Unscharf")));
    }

    @Test
    void pruefung_eines_kaputten_bilds_gibt_eine_verstaendliche_meldung() throws Exception {
        mvc.perform(multipart("/api/aufnahme/pruefen").file(new MockMultipartFile("bild", "v.jpg", "image/jpeg", "kaputt".getBytes()))
                        .with(user("mia")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inOrdnung").value(false))
                .andExpect(jsonPath("$.hinweise[0]").value("Das Foto konnte nicht gelesen werden."));
    }

    @Test
    void mehrere_fotos_werden_ein_dokument() throws Exception {
        byte[] eins = ErfassungUndVerwaltungIT.einzigartigesJpg(), zwei = ErfassungUndVerwaltungIT.einzigartigesJpg();
        String antwort = mvc.perform(multipart("/api/aufnahme")
                        .file(new MockMultipartFile("seiten", "seite-1.jpg", "image/jpeg", eins))
                        .file(new MockMultipartFile("seiten", "seite-2.jpg", "image/jpeg", zwei))
                        .with(user("mia")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.art").value("GESPEICHERT"))
                .andReturn().getResponse().getContentAsString();

        String id = antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1");
        var dokument = ablage.finde(DokumentId.aus(id)).orElseThrow();
        assertThat(dokument.originale()).hasSize(2);
        assertThat(dokument.erfasstVon()).isEqualTo("mia");
    }

    @Test
    void manifest_und_service_worker_sind_ohne_anmeldung_abrufbar() throws Exception {
        mvc.perform(get("/manifest.webmanifest"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"start_url\": \"/aufnehmen\"")))
                .andExpect(content().string(containsString("icon-512.png")));
        mvc.perform(get("/sw.js"))
                .andExpect(status().isOk())
                .andExpect(header().string("Service-Worker-Allowed", "/"))
                .andExpect(header().string("Cache-Control", containsString("no-cache")));
        mvc.perform(get("/icons/icon-192.png")).andExpect(status().isOk());
    }

    @Test
    void service_worker_speichert_keine_dokumente_zwischen() throws Exception {
        mvc.perform(get("/sw.js"))
                .andExpect(content().string(not(containsString("/dokumente"))))
                .andExpect(content().string(containsString("/css/")));
    }
}
