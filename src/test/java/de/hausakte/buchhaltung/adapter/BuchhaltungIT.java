package de.hausakte.buchhaltung.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.buchhaltung.application.Buchhaltung;
import de.hausakte.buchhaltung.domain.Kategorie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BuchhaltungIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired Buchhaltung buchhaltung;

    String inhaber() {
        return jdbc.sql("select id::text from person where art = 'MENSCH' order by name limit 1").query(String.class).single();
    }

    void einrichten() throws Exception {
        mvc.perform(post("/buchhaltung/einstellungen").with(user("daniel")).with(csrf())
                        .param("name", "Daniel Muster").param("anschrift", "Musterweg 1\n12345 Musterstadt").param("steuernummer", "123/456/78901")
                        .param("iban", "DE89 3704 0044 0532 0130 00").param("kleinunternehmer", "on").param("inhaber", inhaber()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void rechnung_schreiben_stellen_bezahlen_und_stornieren() throws Exception {
        einrichten();
        mvc.perform(post("/buchhaltung/rechnungen").with(user("daniel")).with(csrf())
                        .param("neuerKunde", "Beispiel GmbH " + System.nanoTime()).param("neuerKundeAnschrift", "Hauptstr. 2\n12345 Musterstadt")
                        .param("leistungszeitraum", "März 2026")
                        .param("beschreibung0", "Beratung").param("menge0", "2,5").param("einheit0", "Std.").param("preis0", "60,00")
                        .param("beschreibung1", "").param("preis1", "")
                        .param("aktion", "stellen"))
                .andExpect(status().is3xxRedirection());

        var r = jdbc.sql("select id, nummer, dokument_id from rechnung where status = 'GESTELLT' and storno_zu is null order by erstellt_am desc limit 1")
                .query((rs, i) -> new Object[]{rs.getObject(1, UUID.class), rs.getString(2), rs.getObject(3, UUID.class)}).single();
        UUID id = (UUID) r[0];
        assertThat((String) r[1]).matches(LocalDate.now().getYear() + "-\\d{3}");
        assertThat(r[2]).as("PDF im Archiv").isNotNull();
        assertThat(jdbc.sql("select art from dokument where id = :d").param("d", r[2]).query(String.class).single()).isEqualTo("selbststaendigkeit");

        // gestellte Positionen sind unveränderbar
        assertThatThrownBy(() -> jdbc.sql("update rechnung_position set einzelpreis_cent = 1 where rechnung_id = :id").param("id", id).update())
                .hasMessageContaining("unveränderbar");

        mvc.perform(post("/buchhaltung/rechnungen/" + id + "/bezahlt").with(user("daniel")).with(csrf()).param("am", "2026-04-10"))
                .andExpect(status().is3xxRedirection());
        assertThat(buchhaltung.uebersicht(2026).einnahmen()).isGreaterThanOrEqualTo(150_00);

        // Buchungen sind unveränderbar (GoBD)
        assertThatThrownBy(() -> jdbc.sql("update buchung set cent = 1 where rechnung_id = :id").param("id", id).update())
                .hasMessageContaining("unveränderbar");
        assertThatThrownBy(() -> jdbc.sql("delete from buchung where rechnung_id = :id").param("id", id).update())
                .hasMessageContaining("unveränderbar");

        mvc.perform(post("/buchhaltung/rechnungen/" + id + "/storno").with(user("daniel")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.sql("select status from rechnung where id = :id").param("id", id).query(String.class).single()).isEqualTo("STORNIERT");
        assertThat(jdbc.sql("select count(*) from rechnung where storno_zu = :id and nummer is not null").param("id", id).query(Integer.class).single()).isEqualTo(1);
        // Gegenbuchung zur Einnahme (am Storno-Tag)
        assertThat(jdbc.sql("select count(*) from buchung where rechnung_id = :id and storno_zu is not null and cent = -15000").param("id", id)
                .query(Integer.class).single()).isEqualTo(1);

        mvc.perform(get("/buchhaltung/rechnungen").with(user("daniel"))).andExpect(status().isOk());
        mvc.perform(get("/buchhaltung/rechnungen/" + id).with(user("daniel"))).andExpect(content().string(containsString("Beratung")));
    }

    @Test
    void ausgabe_buchen_und_gewinn_in_der_steuer() throws Exception {
        einrichten();
        mvc.perform(post("/buchhaltung/buchen").with(user("daniel")).with(csrf())
                        .param("datum", "2026-05-02").param("kategorie", Kategorie.SOFTWARE.name()).param("betrag", "49,99")
                        .param("beschreibung", "Lizenz Bildbearbeitung"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/buchhaltung").param("jahr", "2026").with(user("daniel")))
                .andExpect(content().string(containsString("Lizenz Bildbearbeitung")))
                .andExpect(content().string(containsString("49,99 €")));
        mvc.perform(get("/buchhaltung/2026.csv").with(user("daniel")))
                .andExpect(content().string(containsString("Lizenz Bildbearbeitung")));
        mvc.perform(get("/steuer/2026/erklaerung").with(user("daniel")))
                .andExpect(content().string(containsString("Buchhaltung (EÜR-Journal)")));
    }

    @Test
    void stellen_ohne_pflichtangaben_wird_abgelehnt() {
        UUID kunde = buchhaltung.kundeAnlegen("Ohne Anschrift " + System.nanoTime(), "", null);
        UUID r = buchhaltung.entwurf(kunde, "", java.util.List.of());
        assertThatThrownBy(() -> buchhaltung.stellen(r)).hasMessageContaining("Pflichtangaben");
    }
}
