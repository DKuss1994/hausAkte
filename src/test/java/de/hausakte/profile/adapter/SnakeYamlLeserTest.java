package de.hausakte.profile.adapter;

import de.hausakte.profile.domain.ProfilFehler;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnakeYamlLeserTest {

    final SnakeYamlLeser leser = new SnakeYamlLeser();

    @Test
    void steuer_und_aufbewahrung_aus_der_yaml_sonst_richtwert() {
        var arten = leser.lesen("""
                - schluessel: rechnung
                  name: Rechnung
                  ziel: x
                  steuer: false
                  aufbewahrung_jahre: dauerhaft
                - schluessel: auto
                  name: Auto
                  ziel: x
                  aufbewahrung_jahre: 7
                - schluessel: bank
                  name: Bank
                  ziel: x
                """);
        assertThat(arten.get(0).steuerrelevant()).isFalse();
        assertThat(arten.get(0).aufbewahrungJahre()).isNull();
        assertThat(arten.get(1).aufbewahrungJahre()).isEqualTo(7);
        assertThat(arten.get(2).aufbewahrungJahre()).isEqualTo(10);
    }

    @Test
    void unsinnige_aufbewahrung_wird_abgelehnt() {
        assertThatThrownBy(() -> leser.lesen("- {schluessel: a1, name: A, ziel: x, aufbewahrung_jahre: lange}"))
                .isInstanceOf(ProfilFehler.class).hasMessageContaining("aufbewahrung_jahre");
    }
}
