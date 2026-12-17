package de.hausakte.gehalt;

import de.hausakte.gehalt.domain.AbrechnungsLeser;
import de.hausakte.gehalt.domain.Geldbetrag;
import de.hausakte.gehalt.domain.Tarif;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Echte Abrechnungen (privat): alles richtig gelesen – oder als „bitte prüfen“ markiert, nie still falsch. */
class GehaltGoldenIT {

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @ValueSource(strings = {"gehalt-2025-12", "gehalt-2026-02"})
    void echte_abrechnung_richtig_oder_markiert(String fall) throws Exception {
        Path ordner = Path.of("testdata/private").resolve(fall);
        Assumptions.assumeTrue(Files.exists(ordner.resolve("ocr-ergebnis.txt")), "Keine privaten Testdaten");
        Map<String, Object> e = new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(ordner.resolve("erwartet.yaml")));
        var a = AbrechnungsLeser.lies(Files.readString(ordner.resolve("ocr-ergebnis.txt"))).geprueft(Tarif.NRW_SICHERHEIT);

        var abweichungen = new ArrayList<String>();
        if (!YearMonth.parse(String.valueOf(e.get("monat"))).equals(a.monat())) abweichungen.add("Monat " + a.monat());
        vergleiche(abweichungen, "Brutto", e.get("brutto"), a.brutto());
        vergleiche(abweichungen, "Netto", e.get("netto"), a.netto());
        vergleiche(abweichungen, "Auszahlung", e.get("auszahlung"), a.auszahlung());
        var erwartetePositionen = (List<Map<String, Object>>) e.get("positionen");
        if (erwartetePositionen.size() != a.positionen().size()) abweichungen.add("Anzahl Lohnarten " + a.positionen().size());
        System.out.printf("=== %s: %s, %d Abweichungen %s, Befunde: %s%n", fall, a.istSicher() ? "SICHER" : "bitte prüfen",
                abweichungen.size(), abweichungen, a.befunde());

        if (!abweichungen.isEmpty()) assertThat(a.istSicher()).as("still falsch: %s", abweichungen).isFalse();
    }

    private static void vergleiche(List<String> abweichungen, String name, Object erwartet, Geldbetrag gelesen) {
        var soll = Geldbetrag.aus(String.format(java.util.Locale.ROOT, "%.2f", ((Number) erwartet).doubleValue()));
        if (!soll.equals(gelesen)) abweichungen.add(name + " " + (gelesen == null ? "unlesbar" : gelesen.anzeige()));
    }
}
