package de.hausakte.steuer;

import de.hausakte.steuer.domain.VorjahresErklaerungLeser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Echte Erklärung 2025 (Taxfix/ERiC-Print), privat: testdata/private/steuer/erklaerung-2025.txt. */
class ErklaerungVorjahrGoldenIT {

    @Test
    void erklaerung_2025() throws Exception {
        Path datei = Path.of("testdata/private/steuer/erklaerung-2025.txt");
        Assumptions.assumeTrue(Files.exists(datei), "Keine privaten Testdaten");
        var e = VorjahresErklaerungLeser.lies(Files.readString(datei)).orElseThrow();
        System.out.println(e);
        assertThat(e.jahr()).isEqualTo(2025);
        assertThat(e.personen()).hasSize(2);
        var a = e.personen().get(0);
        var b = e.personen().get(1);
        assertThat(a.vorname()).isNotBlank();
        assertThat(a.km()).isEqualTo(11);
        assertThat(a.tage()).isEqualTo(132);
        assertThat(a.arbeitsmittel()).isEqualTo(122_00);
        assertThat(a.weitereWerbungskosten()).isEqualTo(238_00);
        assertThat(b.km()).isEqualTo(10);
        assertThat(b.homeofficeTage()).isEqualTo(20);
        assertThat(b.arbeitsmittel()).isEqualTo(110_00);
        assertThat(b.weitereWerbungskosten()).isEqualTo(160_00);
        assertThat(a.posten()).extracting(VorjahresErklaerungLeser.Posten::cent).contains(120_00L, 40_00L);
        assertThat(e.parteispenden()).isEqualTo(120_00);
    }
}
