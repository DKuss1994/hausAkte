package de.hausakte.processing.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ViereckTest {

    @Test
    void ordnet_ecken_im_uhrzeigersinn_ab_oben_links() {
        var v = Viereck.aus(List.of(new Punkt(900, 1200), new Punkt(100, 80), new Punkt(80, 1180), new Punkt(950, 60)));
        assertThat(v.obenLinks()).isEqualTo(new Punkt(100, 80));
        assertThat(v.obenRechts()).isEqualTo(new Punkt(950, 60));
        assertThat(v.untenRechts()).isEqualTo(new Punkt(900, 1200));
        assertThat(v.untenLinks()).isEqualTo(new Punkt(80, 1180));
    }

    @Test
    void zielgroesse_nimmt_die_laengeren_kanten() {
        var v = Viereck.aus(List.of(new Punkt(0, 0), new Punkt(800, 0), new Punkt(780, 1100), new Punkt(20, 1120)));
        assertThat(v.zielBreite()).isEqualTo(800);
        assertThat(v.zielHoehe()).isEqualTo(1120);
    }

    @Test
    void blatt_muss_einen_grossen_teil_des_fotos_fuellen() {
        var gross = Viereck.aus(List.of(new Punkt(50, 50), new Punkt(950, 50), new Punkt(950, 1350), new Punkt(50, 1350)));
        var winzig = Viereck.aus(List.of(new Punkt(10, 10), new Punkt(110, 10), new Punkt(110, 110), new Punkt(10, 110)));
        assertThat(gross.istPlausibel(1000, 1400)).isTrue();
        assertThat(winzig.istPlausibel(1000, 1400)).isFalse();
    }

    @Test
    void verdrehte_ecken_sind_nicht_plausibel() {
        // Kanten kreuzen sich (Schleife statt Viereck)
        var schleife = new Viereck(new Punkt(0, 0), new Punkt(900, 1300), new Punkt(900, 0), new Punkt(0, 1300));
        assertThat(schleife.istPlausibel(1000, 1400)).isFalse();
    }
}
