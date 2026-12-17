package de.hausakte.processing.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AusrichtungTest {

    static final String OSD = """
            Page number: 0
            Orientation in degrees: 270
            Rotate: 90
            Orientation confidence: 7.53
            Script: Latin
            Script confidence: 4.11
            """;

    @Test
    void liest_drehung_und_sicherheit_aus_tesseract_osd() {
        var a = Ausrichtung.ausOsd(OSD);
        assertThat(a.drehungImUhrzeigersinn()).isEqualTo(90);
        assertThat(a.sicherheit()).isEqualTo(7.53);
    }

    @Test
    void dreht_nur_bei_ausreichender_sicherheit() {
        assertThat(Ausrichtung.ausOsd(OSD).sollDrehen()).isTrue();
        assertThat(Ausrichtung.ausOsd(OSD.replace("7.53", "0.40")).sollDrehen()).isFalse();
        assertThat(Ausrichtung.ausOsd(OSD.replace("Rotate: 90", "Rotate: 0")).sollDrehen()).isFalse();
    }

    @Test
    void unlesbare_ausgabe_bedeutet_nicht_drehen() {
        var a = Ausrichtung.ausOsd("Too few characters. Skipping this page");
        assertThat(a.sollDrehen()).isFalse();
        assertThat(a.drehungImUhrzeigersinn()).isZero();
    }
}
