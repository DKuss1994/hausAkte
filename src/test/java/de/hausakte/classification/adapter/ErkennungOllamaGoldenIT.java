package de.hausakte.classification.adapter;

import de.hausakte.classification.application.AusBeispielenLernen;
import de.hausakte.classification.application.DokumentErkennen;
import de.hausakte.classification.application.Lernbeispiel;
import de.hausakte.classification.application.Sprachmodell;
import de.hausakte.classification.domain.Absender;
import de.hausakte.classification.domain.ArtErgebnis;
import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Misst, wie schlau das lokale Sprachmodell (Ollama) beim Einordnen ist – an allen von Hand bestätigten Dokumenten
 * (testdata/private/erkennung-lernen/bestaetigt.jsonl, Export aus der Tabelle lernbeispiel).
 *
 * <p>Für jedes Dokument zählt nur das Wissen aus allen <em>anderen</em> bestätigten Dokumenten (leave-one-out). Gemessen werden:
 * <ul>
 *   <li>Regeln + Lernen (Stufe 1 und 2, ohne Sprachmodell)</li>
 *   <li>Ollama mit den ähnlichsten bestätigten Dokumenten als Beispielen – so wie im Betrieb</li>
 *   <li>Ollama „kalt“, ohne Beispiele – was das Modell allein kann</li>
 * </ul>
 *
 * <p>Dauert Stunden (ein Aufruf ≈ 30 s auf der GTX 970). Läuft deshalb nur mit {@code HAUSAKTE_OLLAMA_MESSEN=1} und dem Profil
 * golden: {@code HAUSAKTE_OLLAMA_MESSEN=1 ./mvnw -B -Pgolden verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false
 * -Dit.test=ErkennungOllamaGoldenIT}. Ergebnisse werden Zeile für Zeile gespeichert; ein abgebrochener Lauf macht beim nächsten Mal
 * dort weiter. Mit {@code HAUSAKTE_OLLAMA_NUR_BERICHT=1} wird nur der Bericht aus den vorhandenen Ergebnissen erstellt.
 */
class ErkennungOllamaGoldenIT {

    static final Path ORDNER = Path.of("testdata/private/erkennung-lernen");
    static final Path DATEN = ORDNER.resolve("bestaetigt.jsonl");

    record Fall(String id, String art, String text) {
    }

    @Test
    void ollama_messen() throws Exception {
        Assumptions.assumeTrue(Files.exists(DATEN), "Keine privaten Testdaten");
        boolean nurBericht = "1".equals(System.getenv("HAUSAKTE_OLLAMA_NUR_BERICHT"));
        Assumptions.assumeTrue(nurBericht || "1".equals(System.getenv("HAUSAKTE_OLLAMA_MESSEN")), "Messung nicht angefordert");
        String modell = Optional.ofNullable(System.getenv("HAUSAKTE_LLM_MODELL")).orElse("qwen2.5:7b-instruct");
        String url = Optional.ofNullable(System.getenv("HAUSAKTE_LLM_URL")).orElse("http://localhost:11434");
        Path ergebnisse = ORDNER.resolve("ollama-" + modell.replaceAll("[^A-Za-z0-9.-]", "_") + ".jsonl");

        var json = JsonMapper.builder().build();
        var faelle = new ArrayList<Fall>();
        for (String zeile : Files.readAllLines(DATEN)) {
            if (zeile.isBlank()) continue;
            JsonNode d = json.readTree(zeile);
            faelle.add(new Fall(d.path("id").asString(), d.path("art").asString(), d.path("text").asString("")));
        }

        if (!nurBericht) {
            var arten = arten();
            var ollama = new OllamaSprachmodell(URI.create(url), modell, json, Duration.ofMinutes(10));
            var alleBeispiele = faelle.stream().map(f -> Lernbeispiel.aus(f.id(), f.art(), f.text(), null)).toList();
            var allgemein = AusBeispielenLernen.allgemeineKennzeichen(
                    faelle.stream().map(f -> Map.entry(f.art(), Absender.kennzeichen(f.text()))).toList());
            var erledigt = new HashSet<String>();
            if (Files.exists(ergebnisse)) {
                for (String z : Files.readAllLines(ergebnisse)) if (!z.isBlank()) erledigt.add(json.readTree(z).path("id").asString());
            }
            int nr = 0;
            for (Fall f : faelle) {
                nr++;
                if (erledigt.contains(f.id())) continue;
                var andere = alleBeispiele.stream().filter(b -> !b.quelle().equals(f.id())).toList();
                ArtErgebnis regeln = DokumentErkennen.artOhneSprachmodell(f.text(), AusBeispielenLernen.ohne(andere, allgemein), arten);
                var nachbarn = AusBeispielenLernen.nachbarn(f.text(), andere).stream().map(AusBeispielenLernen.Treffer::beispiel).toList();

                long t0 = System.nanoTime();
                var mit = ollama.einordnen(f.text(), arten, nachbarn);
                long t1 = System.nanoTime();
                var kalt = ollama.einordnen(f.text(), arten, List.of());
                long t2 = System.nanoTime();

                // wie im Betrieb: Ollama zählt nur, wenn Regeln + Lernen nicht sicher sind, und nur ab „bestätigen“-Sicherheit
                ArtErgebnis gesamt = regeln;
                if (regeln.konfidenz().wert() < Konfidenz.AUTOMATISCH && mit.isPresent() && mit.get().sicherheit() >= Konfidenz.BESTAETIGEN) {
                    gesamt = ArtErkennung.plus(regeln, mit.get().art(), 1, "Sprachmodell");
                }

                var zeile = new LinkedHashMap<String, Object>();
                zeile.put("id", f.id());
                zeile.put("art", f.art());
                zeile.put("regeln", beste(regeln));
                zeile.put("regelnKonfidenz", regeln.konfidenz().wert());
                zeile.put("ollama", mit.map(Sprachmodell.Vorschlag::art).orElse(null));
                zeile.put("ollamaSicherheit", mit.map(Sprachmodell.Vorschlag::sicherheit).orElse(null));
                zeile.put("ollamaGrund", mit.map(Sprachmodell.Vorschlag::begruendung).orElse(null));
                zeile.put("ollamaMs", (t1 - t0) / 1_000_000);
                zeile.put("kalt", kalt.map(Sprachmodell.Vorschlag::art).orElse(null));
                zeile.put("kaltSicherheit", kalt.map(Sprachmodell.Vorschlag::sicherheit).orElse(null));
                zeile.put("kaltMs", (t2 - t1) / 1_000_000);
                zeile.put("gesamt", beste(gesamt));
                zeile.put("gesamtKonfidenz", gesamt.konfidenz().wert());
                Files.writeString(ergebnisse, json.writeValueAsString(zeile) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                System.out.printf("%3d/%d %-24s regeln %-24s ollama %-24s kalt %-24s %5.1f s%n", nr, faelle.size(), f.art(), beste(regeln),
                        zeile.get("ollama"), zeile.get("kalt"), (t2 - t0) / 1e9);
            }
        }

        Assumptions.assumeTrue(Files.exists(ergebnisse), "Noch keine Ergebnisse");
        var zeilen = new ArrayList<JsonNode>();
        for (String z : Files.readAllLines(ergebnisse)) if (!z.isBlank()) zeilen.add(json.readTree(z));
        String bericht = bericht(modell, zeilen);
        Files.writeString(ergebnisse.resolveSibling(ergebnisse.getFileName().toString().replace(".jsonl", "-bericht.md")), bericht);
        System.out.println(bericht);
    }

    static String bericht(String modell, List<JsonNode> z) {
        var sb = new StringBuilder("# Ollama-Messung: " + modell + "\n\n" + z.size() + " bestätigte Dokumente, jedes nur mit dem Wissen aus den anderen.\n\n");
        sb.append("| Verfahren | richtig |\n|---|---|\n");
        zeileTreffer(sb, "Regeln + Lernen (ohne Ollama)", z, n -> true, "regeln");
        zeileTreffer(sb, "Ollama mit Beispielen (wie im Betrieb)", z, n -> true, "ollama");
        zeileTreffer(sb, "Ollama ohne Beispiele (kalt)", z, n -> true, "kalt");
        zeileTreffer(sb, "Gesamt (Regeln + Lernen + Ollama)", z, n -> true, "gesamt");

        Predicate<JsonNode> unsicher = n -> n.path("regelnKonfidenz").asDouble() < Konfidenz.AUTOMATISCH;
        long u = z.stream().filter(unsicher).count();
        sb.append("\n## Wo Ollama im Betrieb gefragt wird\n\nRegeln + Lernen waren bei ").append(u)
                .append(" Dokumenten nicht sicher genug (unter 85 %). Nur dort fragt die App Ollama.\n\n| Verfahren | richtig |\n|---|---|\n");
        zeileTreffer(sb, "Regeln + Lernen", z, unsicher, "regeln");
        zeileTreffer(sb, "Ollama mit Beispielen", z, unsicher, "ollama");
        zeileTreffer(sb, "Gesamt", z, unsicher, "gesamt");
        long geholfen = z.stream().filter(unsicher).filter(n -> !richtig(n, "regeln") && richtig(n, "gesamt")).count();
        long geschadet = z.stream().filter(unsicher).filter(n -> richtig(n, "regeln") && !richtig(n, "gesamt")).count();
        sb.append("\nOllama hat ").append(geholfen).append("-mal die richtige Art nach vorn gebracht und ").append(geschadet)
                .append("-mal eine richtige verdrängt.\n");

        sb.append("\n## Wie gut schätzt Ollama sich selbst ein?\n\n| angegebene Sicherheit | Dokumente | davon richtig |\n|---|---|---|\n");
        double[][] stufen = {{0, 0.6}, {0.6, 0.8}, {0.8, 0.9}, {0.9, 1.01}};
        for (double[] s : stufen) {
            var teil = z.stream().filter(n -> !n.path("ollamaSicherheit").isNull()
                    && n.path("ollamaSicherheit").asDouble() >= s[0] && n.path("ollamaSicherheit").asDouble() < s[1]).toList();
            sb.append(String.format(Locale.GERMAN, "| %d–%d %% | %d | %s |%n", (int) (s[0] * 100), Math.min(100, (int) (s[1] * 100)),
                    teil.size(), prozent(teil.stream().filter(n -> richtig(n, "ollama")).count(), teil.size())));
        }

        sb.append("\n## Nach Dokumentart (Ollama mit Beispielen)\n\n| Art | Dokumente | Regeln + Lernen | Ollama | Ollama kalt |\n|---|---|---|---|---|\n");
        var nachArt = new TreeMap<String, List<JsonNode>>();
        z.forEach(n -> nachArt.computeIfAbsent(n.path("art").asString(), k -> new ArrayList<>()).add(n));
        nachArt.forEach((art, teil) -> sb.append("| ").append(art).append(" | ").append(teil.size())
                .append(" | ").append(prozent(teil.stream().filter(n -> richtig(n, "regeln")).count(), teil.size()))
                .append(" | ").append(prozent(teil.stream().filter(n -> richtig(n, "ollama")).count(), teil.size()))
                .append(" | ").append(prozent(teil.stream().filter(n -> richtig(n, "kalt")).count(), teil.size())).append(" |\n"));

        sb.append("\n## Häufigste Verwechslungen von Ollama (mit Beispielen)\n\n| richtig | Ollama sagte | Anzahl |\n|---|---|---|\n");
        var fehler = new TreeMap<String, Integer>();
        z.stream().filter(n -> !richtig(n, "ollama")).forEach(n -> fehler.merge(n.path("art").asString() + " | " + n.path("ollama").asString("–"), 1, Integer::sum));
        fehler.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(12)
                .forEach(e -> sb.append("| ").append(e.getKey()).append(" | ").append(e.getValue()).append(" |\n"));

        double mitS = z.stream().mapToLong(n -> n.path("ollamaMs").asLong()).average().orElse(0) / 1000;
        double kaltS = z.stream().mapToLong(n -> n.path("kaltMs").asLong()).average().orElse(0) / 1000;
        sb.append(String.format(Locale.GERMAN, "%n## Dauer%n%nIm Schnitt %.1f s pro Dokument mit Beispielen, %.1f s ohne.%n", mitS, kaltS));
        return sb.toString();
    }

    private static void zeileTreffer(StringBuilder sb, String name, List<JsonNode> z, Predicate<JsonNode> filter, String feld) {
        var teil = z.stream().filter(filter).toList();
        sb.append("| ").append(name).append(" | ").append(prozent(teil.stream().filter(n -> richtig(n, feld)).count(), teil.size())).append(" |\n");
    }

    private static boolean richtig(JsonNode n, String feld) {
        return n.path("art").asString().equals(n.path(feld).asString(""));
    }

    private static String prozent(long richtig, long von) {
        return von == 0 ? "–" : String.format(Locale.GERMAN, "%d von %d (%.0f %%)", richtig, von, 100.0 * richtig / von);
    }

    private static String beste(ArtErgebnis e) {
        return e.kandidaten().isEmpty() ? null : e.kandidaten().getFirst().art();
    }

    @SuppressWarnings("unchecked")
    static List<Dokumentart> arten() throws Exception {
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
}
