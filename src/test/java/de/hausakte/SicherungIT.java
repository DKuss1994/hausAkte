package de.hausakte;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Führt den Sicherungstest (deploy/sicherung-test.sh) aus: sichern, löschen, wiederherstellen, vergleichen. */
class SicherungIT {

    @Test
    void sichern_loeschen_wiederherstellen_ergibt_den_alten_stand() throws Exception {
        Process p = new ProcessBuilder("bash", "deploy/sicherung-test.sh").redirectErrorStream(true).start();
        String ausgabe = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(p.waitFor(5, TimeUnit.MINUTES)).isTrue();
        System.out.println(ausgabe);
        assertThat(p.exitValue()).as(ausgabe).isZero();
        assertThat(ausgabe).contains("Sicherungstest bestanden");
    }
}
