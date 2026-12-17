package de.hausakte.profile.domain;

import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AufbewahrungsregelnTest {

    static Dokumentart art(String schluessel) {
        return new Dokumentart(schluessel, schluessel, List.of(), List.of(), "{person}", false, null);
    }

    @Test
    void bekannte_arten_haben_richtwerte() {
        assertThat(art("lohnsteuerbescheinigung").steuerrelevant()).isTrue();
        assertThat(art("lohnsteuerbescheinigung").aufbewahrungJahre()).isEqualTo(10);
        assertThat(art("gehaltsabrechnung").aufbewahrungJahre()).as("bis zur Rente").isNull();
        assertThat(art("rechnung").steuerrelevant()).isTrue();
        assertThat(art("dienstplan").steuerrelevant()).isFalse();
        assertThat(art("dienstplan").aufbewahrungJahre()).isEqualTo(2);
    }

    @Test
    void unbekannte_art_wird_dauerhaft_aufbewahrt_und_ist_nicht_steuerrelevant() {
        assertThat(art("hobby").aufbewahrungJahre()).isNull();
        assertThat(art("hobby").steuerrelevant()).isFalse();
    }

    @Test
    void angaben_in_der_yaml_gehen_vor() {
        var a = new Dokumentart("rechnung", "Rechnung", List.of(), List.of(), "{person}", false, null, false, 5);
        assertThat(a.steuerrelevant()).isFalse();
        assertThat(a.aufbewahrungJahre()).isEqualTo(5);
    }
}
