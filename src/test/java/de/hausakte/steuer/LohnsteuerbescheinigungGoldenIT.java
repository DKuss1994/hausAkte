package de.hausakte.steuer;

import de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser.Feld.BRUTTO;
import static de.hausakte.steuer.domain.LohnsteuerbescheinigungLeser.Feld.LOHNSTEUER;
import static org.assertj.core.api.Assertions.assertThat;

/** Echte Lohnsteuerbescheinigungen (testdata/private/steuer/lstb-*.txt, OCR-Text aus der Datenbank). */
class LohnsteuerbescheinigungGoldenIT {

    @Test
    void echte_bescheinigungen() throws Exception {
        Path ordner = Path.of("testdata/private/steuer");
        Assumptions.assumeTrue(Files.isDirectory(ordner), "Keine privaten Testdaten");
        int gelesen = 0, gesamt = 0;
        try (Stream<Path> dateien = Files.list(ordner)) {
            for (Path f : dateien.filter(p -> p.getFileName().toString().startsWith("lstb-")).sorted().toList()) {
                String text = Files.readString(f);
                if (!LohnsteuerbescheinigungLeser.istLohnsteuerbescheinigung(text)) {
                    System.out.println(f.getFileName() + ": keine Bescheinigung (OCR unvollständig)");
                    continue;
                }
                gesamt++;
                var e = LohnsteuerbescheinigungLeser.lies(text);
                System.out.println(f.getFileName() + ": " + e.jahr().map(String::valueOf).orElse("Jahr ?") + " " + e.werte());
                if (e.wert(BRUTTO) > 0 && e.werte().containsKey(LOHNSTEUER)) gelesen++;
                // Plausibilität: Lohnsteuer und Sozialabgaben nie größer als der Bruttolohn
                e.werte().forEach((feld, wert) -> {
                    if (feld != BRUTTO && e.wert(BRUTTO) > 0) assertThat(wert).as(f + " " + feld).isLessThan(e.wert(BRUTTO));
                });
            }
        }
        System.out.println("=== " + gelesen + " von " + gesamt + " mit Brutto und Lohnsteuer");
        // Stand 12/2026: die drei Bescheinigungen mit vollständigem OCR-Text (2023, 2024, eine ältere); bei den übrigen alten
        // Scans fehlt die Betragsspalte im Text ganz – dort gibt es nichts zu lesen.
        assertThat(gelesen).isGreaterThanOrEqualTo(3);
    }
}
