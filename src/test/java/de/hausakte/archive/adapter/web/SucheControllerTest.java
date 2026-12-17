package de.hausakte.archive.adapter.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SucheControllerTest {

    @Test
    void gespeicherte_abfrage_enthaelt_nur_bekannte_nicht_leere_parameter() {
        assertThat(SucheController.erlaubteAbfrage("q=Strom+K%C3%BCndigung&art=rechnung&person=&evil=1&_csrf=x"))
                .isEqualTo("q=Strom%20K%C3%BCndigung&art=rechnung");
        assertThat(SucheController.erlaubteAbfrage("")).isEmpty();
        assertThat(SucheController.erlaubteAbfrage("schnell=monat")).isEqualTo("schnell=monat");
    }
}
