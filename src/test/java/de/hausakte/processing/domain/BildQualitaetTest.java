package de.hausakte.processing.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BildQualitaetTest {

    @Test
    void gutes_foto_hat_keine_warnungen() {
        assertThat(BildQualitaet.bewerte(new Messwerte(400, 170, 60))).isEmpty();
    }

    @Test
    void unscharfes_foto_wird_gemeldet() {
        assertThat(BildQualitaet.bewerte(new Messwerte(20, 170, 60)))
                .containsExactly(Warnung.UNSCHARF);
        assertThat(Warnung.UNSCHARF.text()).contains("unscharf");
    }

    @Test
    void dunkles_und_ueberbelichtetes_foto_werden_gemeldet() {
        assertThat(BildQualitaet.bewerte(new Messwerte(400, 60, 60))).containsExactly(Warnung.ZU_DUNKEL);
        assertThat(BildQualitaet.bewerte(new Messwerte(400, 245, 60))).containsExactly(Warnung.UEBERBELICHTET);
    }

    @Test
    void flaues_foto_wird_gemeldet() {
        assertThat(BildQualitaet.bewerte(new Messwerte(400, 170, 12))).containsExactly(Warnung.WENIG_KONTRAST);
    }

    @Test
    void alle_warnungen_haben_deutsche_texte() {
        for (Warnung w : Warnung.values()) assertThat(w.text()).isNotBlank();
    }
}
