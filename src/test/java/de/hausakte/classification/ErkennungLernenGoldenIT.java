package de.hausakte.classification;

import de.hausakte.classification.application.AusBeispielenLernen;
import de.hausakte.classification.application.DokumentErkennen;
import de.hausakte.classification.application.Lernbeispiel;
import de.hausakte.classification.domain.Entscheidung;
import de.hausakte.classification.domain.Erkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.classification.domain.PersonErkennung;
import de.hausakte.classification.domain.PersonMerkmale;
import de.hausakte.identity.PersonId;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Misst, wie gut die Erkennung aus Bestätigungen lernt. Grundlage: die von Hand bestätigten Dokumente
 * (testdata/private/erkennung-lernen/bestaetigt.jsonl, Export aus der Datenbank). Die Dokumente werden in der Reihenfolge
 * ihrer Bestätigung durchgespielt: Jedes wird nur mit dem Wissen aus den vorher bestätigten erkannt, danach wird daraus gelernt
 * – wie im echten Betrieb. Ohne Sprachmodell (das zählt ohnehin nur einen Punkt).
 *
 * <p>Kriterium: Es wird nie automatisch falsch einsortiert. Die übrigen Zahlen zeigen den Fortschritt.
 */
class ErkennungLernenGoldenIT {

    static final Path DATEI = Path.of("testdata/private/erkennung-lernen/bestaetigt.jsonl");

    enum Ausgang { AUTOMATISCH_RICHTIG, BESTAETIGEN_RICHTIG, BESTAETIGEN_FALSCH, NACHFRAGE, AUTOMATISCH_FALSCH }

    @Test
    void lernen_aus_bestaetigungen() throws Exception {
        Assumptions.assumeTrue(Files.exists(DATEI), "Keine privaten Testdaten");
        var arten = ErkennungGoldenIT.standardArten();
        Map<String, PersonId> ids = new HashMap<>();
        for (String name : List.of("Daniel Mustermann", "Mia Mustermann", "Emil Mustermann", "Haushalt")) ids.put(name, PersonId.neu());
        Map<PersonId, List<String>> nummern = new HashMap<>();
        List<Lernbeispiel> beispiele = new ArrayList<>();
        Map<Ausgang, Integer> zaehler = new HashMap<>();
        var json = JsonMapper.builder().build();

        for (String zeile : Files.readAllLines(DATEI)) {
            JsonNode d = json.readTree(zeile);
            String text = d.path("text").asString(""), art = d.path("art").asString();
            String person = d.path("person").isNull() ? null : d.path("person").asString();

            var personen = ids.entrySet().stream().map(e -> new PersonMerkmale(e.getValue(), e.getKey(), e.getKey().equals("Haushalt"),
                    nummern.getOrDefault(e.getValue(), List.of()))).toList();
            Entscheidung e = Erkennung.entscheide(DokumentErkennen.artOhneSprachmodell(text, beispiele, arten),
                    AusBeispielenLernen.person(PersonErkennung.erkenne(text, personen), text, beispiele), arten, personen);
            String erkanntePerson = e.hauptperson() == null ? null
                    : ids.entrySet().stream().filter(x -> x.getValue().equals(e.hauptperson())).findFirst().orElseThrow().getKey();
            boolean richtig = e.art().equals(art) && (person == null || person.equals(erkanntePerson));
            Ausgang ausgang = switch (e.stufe()) {
                case AUTOMATISCH -> richtig ? Ausgang.AUTOMATISCH_RICHTIG : Ausgang.AUTOMATISCH_FALSCH;
                case BESTAETIGEN -> richtig ? Ausgang.BESTAETIGEN_RICHTIG : Ausgang.BESTAETIGEN_FALSCH;
                case KLAEREN -> Ausgang.NACHFRAGE;
            };
            zaehler.merge(ausgang, 1, Integer::sum);
            if (ausgang == Ausgang.AUTOMATISCH_FALSCH || ausgang == Ausgang.BESTAETIGEN_FALSCH) {
                System.out.println("    Gründe: " + e.gruende());
            }
            System.out.printf("%-20s %-24s %-11s | erkannt %-24s %-11s %s%n", ausgang, art, person, e.art(), erkanntePerson,
                    e.stufe() == Konfidenz.Stufe.KLAEREN ? e.frage() : e.konfidenz().prozent());

            // lernen wie nach einer Bestätigung von Hand
            beispiele.add(Lernbeispiel.aus(d.path("id").asString(), art, text, person == null ? null : ids.get(person)));
            if (person != null) {
                var vergeben = new HashSet<String>();
                nummern.values().forEach(vergeben::addAll);
                nummern.computeIfAbsent(ids.get(person), x -> new ArrayList<>()).addAll(DokumentErkennen.neueNummern(text, vergeben));
            }
        }
        System.out.println("=== Ergebnis: " + zaehler);
        assertThat(zaehler.getOrDefault(Ausgang.AUTOMATISCH_FALSCH, 0)).as("automatisch falsch einsortiert").isZero();
    }
}
