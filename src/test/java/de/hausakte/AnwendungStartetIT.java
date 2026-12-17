package de.hausakte;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnwendungStartetIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void ohne_anmeldung_geht_es_zur_loginseite() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginseite_ist_deutsch() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Anmelden")));
    }

    @Test
    void admin_kann_sich_anmelden() throws Exception {
        mvc.perform(formLogin().user("daniel").password(ADMIN_PASSWORT)).andExpect(authenticated());
    }

    @Test
    @org.springframework.security.test.context.support.WithMockUser(username = "daniel")
    void startseite_begruesst_angemeldeten_benutzer() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Hallo daniel")));
    }

    @Test
    void falsches_passwort_wird_abgelehnt() throws Exception {
        mvc.perform(formLogin().user("daniel").password("falsch")).andExpect(unauthenticated());
    }

    @Test
    void migrationen_richten_suche_ein() {
        var erweiterungen = jdbc.queryForList("select extname from pg_extension", String.class);
        assertThat(erweiterungen).contains("pg_trgm", "unaccent");
    }

    @Test
    void gesundheitsstatus_ist_ohne_anmeldung_abfragbar() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
