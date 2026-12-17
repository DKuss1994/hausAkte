package de.hausakte.capture.domain;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZipEntpackerTest {

    record Eintrag(String name, byte[] inhalt) {}

    static byte[] zip(Eintrag... eintraege) throws IOException {
        var puffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(puffer)) {
            for (var e : eintraege) {
                zip.putNextEntry(new ZipEntry(e.name()));
                zip.write(e.inhalt());
                zip.closeEntry();
            }
        }
        return puffer.toByteArray();
    }

    List<Eintrag> entpacke(byte[] zip, ZipGrenzen grenzen) throws IOException {
        var gefunden = new ArrayList<Eintrag>();
        new ZipEntpacker(grenzen).entpacke(new ByteArrayInputStream(zip),
                (name, inhalt) -> gefunden.add(new Eintrag(name, inhalt.readAllBytes())));
        return gefunden;
    }

    @Test
    void liefert_alle_dateien_mit_inhalt() throws IOException {
        var gefunden = entpacke(zip(new Eintrag("a.jpg", new byte[]{1, 2}), new Eintrag("b.pdf", new byte[]{3})),
                ZipGrenzen.STANDARD);
        assertThat(gefunden).extracting(Eintrag::name).containsExactly("a.jpg", "b.pdf");
        assertThat(gefunden.get(0).inhalt()).containsExactly(1, 2);
    }

    @Test
    void ueberspringt_ordner_und_systemdateien() throws IOException {
        var gefunden = entpacke(zip(new Eintrag("scans/", new byte[0]), new Eintrag("__MACOSX/._a.jpg", new byte[]{9}),
                new Eintrag(".DS_Store", new byte[]{9}), new Eintrag("scans/a.jpg", new byte[]{1})), ZipGrenzen.STANDARD);
        assertThat(gefunden).extracting(Eintrag::name).containsExactly("a.jpg");
    }

    @Test
    void pfade_im_zip_koennen_nichts_ausserhalb_erreichen() throws IOException {
        var gefunden = entpacke(zip(new Eintrag("../../etc/passwd.jpg", new byte[]{1}),
                new Eintrag("C:\\Windows\\boese.pdf", new byte[]{1})), ZipGrenzen.STANDARD);
        assertThat(gefunden).extracting(Eintrag::name).containsExactly("passwd.jpg", "boese.pdf");
    }

    @Test
    void zip_bombe_wird_gestoppt() throws IOException {
        var gross = new byte[10_000]; // komprimiert winzig, entpackt groß
        assertThatThrownBy(() -> entpacke(zip(new Eintrag("a.jpg", gross)), new ZipGrenzen(10, 5_000)))
                .isInstanceOf(ZipAbgelehnt.class)
                .hasMessageContaining("zu groß");
    }

    @Test
    void zu_viele_dateien_werden_abgelehnt() throws IOException {
        assertThatThrownBy(() -> entpacke(zip(new Eintrag("a.jpg", new byte[]{1}), new Eintrag("b.jpg", new byte[]{1}),
                new Eintrag("c.jpg", new byte[]{1})), new ZipGrenzen(2, 1_000_000)))
                .isInstanceOf(ZipAbgelehnt.class)
                .hasMessageContaining("mehr als 2 Dateien");
    }
}
