package de.hausakte.capture.domain;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.awt.image.RescaleOp;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class BildqualitaetTest {

    /** Ein „fotografiertes Blatt“: weißes Papier mit Textzeilen, etwas grauer Rand. */
    static BufferedImage blatt() {
        var bild = new BufferedImage(1000, 1400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        g.setColor(new Color(120, 110, 100));
        g.fillRect(0, 0, 1000, 1400);
        g.setColor(new Color(235, 235, 230));
        g.fillRect(60, 60, 880, 1280);
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        for (int y = 140; y < 1300; y += 34) {
            g.drawString("Sehr geehrte Damen und Herren, hiermit erhalten Sie 12,34 EUR", 100, y);
        }
        g.dispose();
        return bild;
    }

    static BufferedImage unscharf(BufferedImage bild, int radius) {
        int n = 2 * radius + 1;
        float[] werte = new float[n * n];
        Arrays.fill(werte, 1f / (n * n));
        BufferedImage ergebnis = bild;
        for (int i = 0; i < 2; i++) {
            ergebnis = new ConvolveOp(new Kernel(n, n, werte), ConvolveOp.EDGE_NO_OP, null).filter(ergebnis, null);
        }
        return ergebnis;
    }

    static BufferedImage heller(BufferedImage bild, float faktor, float plus) {
        return new RescaleOp(faktor, plus, null).filter(bild, null);
    }

    @Test
    void scharfes_helles_blatt_ist_in_ordnung() {
        var p = Bildqualitaet.pruefe(blatt(), 3000, 4000);
        assertThat(p.hinweise()).isEmpty();
        assertThat(p.inOrdnung()).isTrue();
    }

    @Test
    void verwackeltes_foto_ist_unscharf() {
        var p = Bildqualitaet.pruefe(unscharf(blatt(), 4), 3000, 4000);
        assertThat(p.inOrdnung()).isFalse();
        assertThat(p.hinweise()).containsExactly(Bildqualitaet.UNSCHARF);
    }

    @Test
    void leicht_weiches_foto_ist_noch_in_ordnung() {
        assertThat(Bildqualitaet.pruefe(unscharf(blatt(), 1), 3000, 4000).hinweise()).isEmpty();
    }

    @Test
    void zu_dunkles_foto() {
        var p = Bildqualitaet.pruefe(heller(blatt(), 0.25f, 0), 3000, 4000);
        assertThat(p.hinweise()).contains(Bildqualitaet.DUNKEL);
    }

    @Test
    void ueberbelichtetes_foto() {
        var p = Bildqualitaet.pruefe(heller(blatt(), 1f, 120), 3000, 4000);
        assertThat(p.hinweise()).contains(Bildqualitaet.HELL);
    }

    @Test
    void leeres_bild_hat_keinen_inhalt() {
        var leer = new BufferedImage(1000, 1400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = leer.createGraphics();
        g.setColor(new Color(200, 200, 200));
        g.fillRect(0, 0, 1000, 1400);
        g.dispose();
        assertThat(Bildqualitaet.pruefe(leer, 3000, 4000).hinweise()).containsExactly(Bildqualitaet.UNSCHARF);
    }

    @Test
    void zu_kleine_aufloesung() {
        var p = Bildqualitaet.pruefe(blatt(), 640, 480);
        assertThat(p.hinweise()).containsExactly(Bildqualitaet.KLEIN);
    }

    @Test
    void ohne_angabe_zaehlt_die_groesse_des_pruefbilds() {
        assertThat(Bildqualitaet.pruefe(blatt(), 0, 0).hinweise()).containsExactly(Bildqualitaet.KLEIN);
    }

    @Test
    void grosses_bild_wird_verkleinert_und_bleibt_scharf() {
        var gross = new BufferedImage(2000, 2800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = gross.createGraphics();
        g.drawImage(blatt(), 0, 0, 2000, 2800, null);
        g.dispose();
        assertThat(Bildqualitaet.pruefe(gross, 0, 0).hinweise()).isEmpty();
    }
}
