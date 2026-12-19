package de.hausakte.steuer;

import de.hausakte.steuer.domain.BescheidLeser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Echte (gescannte) Steuerbescheide, privat: testdata/private/steuer/bescheid-*.txt. */
class BescheidGoldenIT {

    @Test
    void bescheide() throws Exception {
        Path ordner = Path.of("testdata/private/steuer");
        Assumptions.assumeTrue(Files.isDirectory(ordner), "Keine privaten Testdaten");
        try (var dateien = Files.list(ordner)) {
            for (Path f : dateien.filter(p -> p.getFileName().toString().startsWith("bescheid-")).sorted().toList()) {
                var b = BescheidLeser.lies(Files.readString(f));
                System.out.println(f.getFileName() + ": " + b.map(x -> x.jahr() + " vom " + x.datum() + " ESt " + x.einkommensteuer()
                        + " Soli " + x.soli() + " Erstattung " + x.erstattung() + " zvE " + x.zvE() + " Frist " + x.einspruchsfrist().orElse(null)
                        + " Hinweise " + x.hinweise().stream().map(h -> h.art() + ":" + h.text().substring(0, Math.min(60, h.text().length()))).toList())
                        .orElse("kein Bescheid erkannt"));
            }
        }
        Path b2025 = ordner.resolve("bescheid-b541c183.txt");
        Assumptions.assumeTrue(Files.exists(b2025));
        var b = BescheidLeser.lies(Files.readString(b2025)).orElseThrow();
        assertThat(b.jahr()).isEqualTo(2025);
        assertThat(b.datum()).isEqualTo(LocalDate.of(2026, 7, 15));
        assertThat(b.einkommensteuer()).isEqualTo(4_275_00);
        assertThat(b.soli()).isZero();
        assertThat(b.erstattung()).isEqualTo(415_00);
        assertThat(b.zvE()).isEqualTo(32_765_00);
        assertThat(b.hinweise()).anyMatch(h -> h.art() == BescheidLeser.Art.KEINE_WIRKUNG);
    }
}
