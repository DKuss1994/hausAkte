package de.hausakte.classification;

import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.Erkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.classification.domain.PersonErkennung;
import de.hausakte.classification.domain.PersonMerkmale;
import de.hausakte.identity.PersonId;
import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Erkennung mit den echten OCR-Texten (Datei ocr-ergebnis.txt je Fall in testdata/private, erzeugt von OcrGoldenIT) und den
 * Standard-Dokumentarten. Kriterium: richtig erkannt oder Rückfrage – nie automatisch falsch einsortiert.
 */
class ErkennungGoldenIT {

    static final Path PRIVAT = Path.of("testdata/private");

    @SuppressWarnings("unchecked")
    static List<Dokumentart> standardArten() throws Exception {
        var liste = (List<Map<String, Object>>) new Yaml(new SafeConstructor(new LoaderOptions()))
                .load(Files.readString(Path.of("src/main/resources/profile/dokumentarten.yaml")));
        var arten = new ArrayList<Dokumentart>();
        for (var m : liste) {
            arten.add(new Dokumentart((String) m.get("schluessel"), (String) m.get("name"),
                    (List<String>) m.getOrDefault("schluesselwoerter", List.of()), (List<String>) m.getOrDefault("ausschluss", List.of()),
                    (String) m.get("ziel"), Boolean.TRUE.equals(m.get("kann_weg")), (String) m.get("standard_person")));
        }
        arten.add(new Dokumentart("sonstiges", "Sonstiges", List.of(), List.of(), "{person}/Sonstiges", false, null));
        return arten;
    }

    @TestFactory
    Stream<DynamicTest> echte_dokumente_richtig_oder_rueckfrage() throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(PRIVAT), "Keine privaten Testdaten");
        var arten = standardArten();
        var personen = List.of(new PersonMerkmale(PersonId.neu(), "Daniel Mustermann", false, List.of()),
                new PersonMerkmale(PersonId.neu(), "Mia Mustermann", false, List.of()),
                new PersonMerkmale(PersonId.neu(), "Emil Mustermann", false, List.of()),
                new PersonMerkmale(PersonId.neu(), "Haushalt", true, List.of()));
        try (var faelle = Files.list(PRIVAT)) {
            return faelle.filter(f -> Files.exists(f.resolve("erkennung-erwartet.txt")) && Files.exists(f.resolve("ocr-ergebnis.txt")))
                    .sorted().map(f -> DynamicTest.dynamicTest(f.getFileName().toString(), () -> {
                        var erwartet = new java.util.Properties();
                        erwartet.load(Files.newBufferedReader(f.resolve("erkennung-erwartet.txt")));
                        String text = Files.readString(f.resolve("ocr-ergebnis.txt"));
                        var e = Erkennung.entscheide(ArtErkennung.bewerte(text, arten), PersonErkennung.erkenne(text, personen), arten, personen);
                        String person = e.hauptperson() == null ? "" : personen.stream().filter(p -> p.person().equals(e.hauptperson()))
                                .findFirst().orElseThrow().name();
                        boolean richtig = e.art().equals(erwartet.getProperty("art")) && person.equals(erwartet.getProperty("person"));
                        System.out.printf("=== %-32s %-12s art=%-20s person=%-12s %s  Gründe: %s%n", f.getFileName(), e.stufe(), e.art(),
                                person, e.konfidenz().prozent(), e.gruende());
                        if (e.stufe() != Konfidenz.Stufe.KLAEREN) {
                            assertThat(richtig).as("%s: automatisch eingeordnet als %s/%s", f.getFileName(), e.art(), person).isTrue();
                        }
                    })).toList().stream();
        }
    }
}
