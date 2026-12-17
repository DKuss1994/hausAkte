package de.hausakte.shared;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PruefsummeTest {

    @Test
    void berechnet_sha256_als_kleingeschriebenes_hex() {
        var summe = Pruefsumme.von("abc".getBytes(StandardCharsets.US_ASCII));
        assertThat(summe.hex()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void gleicher_inhalt_gleiche_summe() {
        assertThat(Pruefsumme.von(new byte[]{1, 2, 3})).isEqualTo(Pruefsumme.von(new byte[]{1, 2, 3}));
    }

    @Test
    void akzeptiert_nur_gueltige_hexwerte() {
        assertThat(Pruefsumme.ausHex("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD").hex())
                .startsWith("ba7816bf");
        assertThatThrownBy(() -> Pruefsumme.ausHex("xyz")).isInstanceOf(IllegalArgumentException.class);
    }
}
