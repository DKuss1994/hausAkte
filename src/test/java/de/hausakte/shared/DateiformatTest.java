package de.hausakte.shared;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class DateiformatTest {

    static byte[] bytes(int... werte) {
        byte[] b = new byte[werte.length];
        for (int i = 0; i < werte.length; i++) b[i] = (byte) werte[i];
        return b;
    }

    static byte[] heic(String marke) {
        byte[] b = new byte[16];
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, b, 4, 4);
        System.arraycopy(marke.getBytes(StandardCharsets.US_ASCII), 0, b, 8, 4);
        return b;
    }

    @Test
    void erkennt_jpg_am_inhalt() {
        assertThat(Dateiformat.erkenne(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 0))).isEqualTo(Dateiformat.JPG);
    }

    @Test
    void erkennt_png() {
        assertThat(Dateiformat.erkenne(bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A))).isEqualTo(Dateiformat.PNG);
    }

    @Test
    void erkennt_pdf() {
        assertThat(Dateiformat.erkenne("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII))).isEqualTo(Dateiformat.PDF);
    }

    @Test
    void erkennt_zip() {
        assertThat(Dateiformat.erkenne(bytes('P', 'K', 3, 4, 0, 0))).isEqualTo(Dateiformat.ZIP);
    }

    @Test
    void erkennt_heic_vom_iphone_und_heif_varianten() {
        assertThat(Dateiformat.erkenne(heic("heic"))).isEqualTo(Dateiformat.HEIC);
        assertThat(Dateiformat.erkenne(heic("heix"))).isEqualTo(Dateiformat.HEIC);
        assertThat(Dateiformat.erkenne(heic("mif1"))).isEqualTo(Dateiformat.HEIC);
    }

    @Test
    void mp4_ist_kein_heic() {
        assertThat(Dateiformat.erkenne(heic("isom"))).isEqualTo(Dateiformat.UNBEKANNT);
    }

    @Test
    void textdatei_mit_falscher_endung_wird_nicht_erkannt() {
        assertThat(Dateiformat.erkenne("Hallo, ich bin kein Bild".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(Dateiformat.UNBEKANNT);
    }

    @Test
    void leere_oder_zu_kurze_datei_ist_unbekannt() {
        assertThat(Dateiformat.erkenne(new byte[0])).isEqualTo(Dateiformat.UNBEKANNT);
        assertThat(Dateiformat.erkenne(bytes(0xFF))).isEqualTo(Dateiformat.UNBEKANNT);
    }

    @Test
    void kennt_dateiendung_und_unterstuetzung() {
        assertThat(Dateiformat.JPG.endung()).isEqualTo("jpg");
        assertThat(Dateiformat.HEIC.endung()).isEqualTo("heic");
        assertThat(Dateiformat.PDF.istUnterstuetzt()).isTrue();
        assertThat(Dateiformat.UNBEKANNT.istUnterstuetzt()).isFalse();
    }
}
