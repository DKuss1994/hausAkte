package de.hausakte.steuer.adapter;

import de.hausakte.IntegrationsTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SteuerIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Autowired de.hausakte.steuer.application.SteuerbelegeSammeln sammeln;

    @AfterEach
    void aufraeumen() {
        jdbc.sql("delete from steuer_angaben").update();
        jdbc.sql("delete from dokument where titel = 'steuer-it'").update();
    }

    @Test
    void kita_beleg_wird_gesammelt_und_kann_verworfen_werden() throws Exception {
        var id = java.util.UUID.randomUUID();
        jdbc.sql("""
                        insert into dokument (id, titel, status, erfasst_am, erfasst_von, warnungen, kann_weg, stapel_pos, art, text, datum)
                        values (:id, 'steuer-it', 'FERTIG', now(), 'test', '{}', false, 0, 'kita-schule',
                                'Festsetzung Elternbeitrag Kindertagesstätte\nGesamtbetrag 2.160,00 €', date '2026-02-01')""")
                .param("id", id).update();
        sammeln.bearbeite(id); // ohne Sprachmodell: Betragssuche

        mvc.perform(get("/steuer/2026/erklaerung").with(user("daniel")))
                .andExpect(content().string(containsString("Gesammelte Belege (1)")))
                .andExpect(content().string(containsString("2.160,00 €")))
                .andExpect(content().string(containsString("aus 1 Belegen")));

        String posten = jdbc.sql("select id::text from steuer_posten where dokument_id = :id").param("id", id).query(String.class).single();
        mvc.perform(post("/steuer/2026/posten/" + posten).with(user("daniel")).with(csrf()).param("aktion", "weg"))
                .andExpect(status().is3xxRedirection());
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("select status from steuer_posten where id = cast(:p as uuid)").param("p", posten)
                .query(String.class).single()).isEqualTo("VERWORFEN");

        sammeln.bearbeite(id); // erneute Prüfung lässt Verworfenes in Ruhe und legt nichts doppelt an
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("select count(*) from steuer_posten where dokument_id = :id").param("id", id)
                .query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void ausfuellhilfe_rechnet_mit_werten_von_hand() throws Exception {
        mvc.perform(get("/steuer/2026/erklaerung").with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ausfüllhilfe")));

        String erste = jdbc.sql("select id::text from person where art = 'MENSCH' order by name limit 1").query(String.class).single();
        mvc.perform(post("/steuer/2026/erklaerung").with(user("daniel")).with(csrf())
                        .param("partner1", erste).param("partner2", "keine")
                        .param(erste + ".brutto", "40.000,00").param(erste + ".lohnsteuer", "6.000").param(erste + ".gewinn", "0")
                        .param("haushalt.kinder", "0").param("haushalt.kindergeldMonate", "0"))
                .andExpect(status().is3xxRedirection());

        // 40 000 − 1 230 Pauschbetrag − 36 Sonderausgaben = 38 734 → Grundtarif 6 811 €; gezahlt 6 000 → Nachzahlung 811 €
        mvc.perform(get("/steuer/2026/erklaerung").with(user("daniel")))
                .andExpect(content().string(containsString("811,00 € Nachzahlung")))
                .andExpect(content().string(containsString("von Hand")));
    }

    @Test
    void falsche_eingabe_wird_gemeldet() throws Exception {
        mvc.perform(post("/steuer/2026/erklaerung").with(user("daniel")).with(csrf()).param("haushalt.kinderbetreuung", "viel"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/steuer/2026/erklaerung").with(user("daniel")))
                .andExpect(status().isOk());
    }

    @Test
    void jahre_ohne_regeln_gibt_es_nicht() throws Exception {
        mvc.perform(get("/steuer/2025/erklaerung").with(user("daniel"))).andExpect(status().isNotFound());
    }
}
