package de.hausakte.classification.adapter;

import de.hausakte.classification.application.Lernbeispiel;
import de.hausakte.classification.application.Sprachmodell;
import de.hausakte.profile.Dokumentart;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lokales Sprachmodell über die Ollama-API (/api/chat) mit JSON-Schema als Antwortformat. Nichts verlässt den Rechner. */
class OllamaSprachmodell implements Sprachmodell, de.hausakte.classification.application.Zusammenfasser {

    static final int MAX_TEXT = 2500;
    private static final String SYSTEM = "Du sortierst deutsche Papierdokumente einer Familie in Dokumentarten ein. "
            + "Wähle genau eine Art aus der Liste. Wenn nichts passt, wähle „sonstiges“. "
            + "Bescheide über Elterngeld, Elternzeit oder Kindergeld sind Behördenschreiben (behoerde) – "
            + "auch wenn darin Einkommen, Lohnsteuer oder Gehaltsabrechnungen erwähnt werden. Antworte ausschließlich mit JSON.";

    private final URI basis;
    private final String modell;
    private final JsonMapper json;
    private final Duration zeitlimit;
    private final HttpClient http;

    OllamaSprachmodell(URI basis, String modell, JsonMapper json, Duration zeitlimit) {
        this.basis = basis;
        this.modell = modell;
        this.json = json;
        this.zeitlimit = zeitlimit;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Optional<Vorschlag> einordnen(String text, List<Dokumentart> arten, List<Lernbeispiel> beispiele) {
        var anfrage = new LinkedHashMap<String, Object>();
        anfrage.put("model", modell);
        anfrage.put("stream", false);
        anfrage.put("format", Map.of("type", "object", "required", List.of("art", "sicherheit", "begruendung"),
                "properties", Map.of(
                        "art", Map.of("type", "string", "enum", arten.stream().map(Dokumentart::schluessel).toList()),
                        "sicherheit", Map.of("type", "number"),
                        "begruendung", Map.of("type", "string"))));
        anfrage.put("options", Map.of("temperature", 0, "num_ctx", 4096));
        anfrage.put("messages", List.of(Map.of("role", "system", "content", SYSTEM),
                Map.of("role", "user", "content", prompt(text, arten, beispiele))));
        try {
            JsonNode inhalt = senden(anfrage);
            if (!inhalt.has("art")) return Optional.empty();
            return Optional.of(new Vorschlag(inhalt.path("art").asString(),
                    Math.max(0, Math.min(1, inhalt.path("sicherheit").asDouble())), inhalt.path("begruendung").asString()));
        } catch (Unlesbar e) {
            return Optional.empty();
        }
    }

    static final int MAX_ZUSAMMENFASSUNG = 6000;
    private static final String SYSTEM_ZUSAMMENFASSUNG = "Du fasst deutsche Briefe und Bescheide für eine Familie zusammen. "
            + "Schreibe einfach und sachlich auf Deutsch. Erfinde nichts: nur was im Text steht. Antworte ausschließlich mit JSON.";

    @Override
    public Optional<Zusammenfassung> zusammenfassen(String text) {
        var anfrage = new LinkedHashMap<String, Object>();
        anfrage.put("model", modell);
        anfrage.put("stream", false);
        anfrage.put("format", Map.of("type", "object", "required", List.of("kurz", "punkte"),
                "properties", Map.of("kurz", Map.of("type", "string"),
                        "punkte", Map.of("type", "array", "items", Map.of("type", "string")))));
        anfrage.put("options", Map.of("temperature", 0, "num_ctx", 6144));
        anfrage.put("messages", List.of(Map.of("role", "system", "content", SYSTEM_ZUSAMMENFASSUNG),
                Map.of("role", "user", "content", "Text (aus der Texterkennung, kann Lesefehler enthalten):\n\"\"\"\n"
                        + text.substring(0, Math.min(MAX_ZUSAMMENFASSUNG, text.length()))
                        + "\n\"\"\"\n\nGib kurz (1 bis 3 Sätze: wer schreibt, worum geht es) und punkte (höchstens 5 Stichpunkte: "
                        + "was ist zu tun, Beträge, Fristen, Termine – leer lassen, wenn nichts zu tun ist) an.")));
        try {
            JsonNode inhalt = senden(anfrage);
            String kurz = inhalt.path("kurz").asString();
            if (kurz == null || kurz.isBlank()) return Optional.empty();
            var punkte = new java.util.ArrayList<String>();
            inhalt.path("punkte").forEach(p -> {
                if (!p.asString().isBlank() && punkte.size() < 5) punkte.add(p.asString().strip());
            });
            return Optional.of(new Zusammenfassung(kurz.strip(), punkte));
        } catch (Unlesbar e) {
            return Optional.empty();
        }
    }

    private static final class Unlesbar extends Exception {
    }

    private JsonNode senden(Map<String, Object> anfrage) throws Unlesbar {
        HttpResponse<String> antwort;
        try {
            antwort = http.send(HttpRequest.newBuilder(basis.resolve("/api/chat")).timeout(zeitlimit)
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(anfrage), StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new NichtErreichbar(e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NichtErreichbar("unterbrochen");
        }
        if (antwort.statusCode() != 200) throw new NichtErreichbar("Ollama antwortet mit " + antwort.statusCode() + ": " + antwort.body());
        try {
            return json.readTree(json.readTree(antwort.body()).path("message").path("content").asString());
        } catch (RuntimeException unlesbar) {
            throw new Unlesbar();
        }
    }

    static String prompt(String text, List<Dokumentart> arten, List<Lernbeispiel> beispiele) {
        var sb = new StringBuilder("Dokumentarten:\n");
        for (Dokumentart a : arten) {
            sb.append("- ").append(a.schluessel()).append(": ").append(a.name());
            if (!a.schluesselwoerter().isEmpty()) {
                sb.append(" (typisch: ").append(String.join(", ", a.schluesselwoerter().stream().limit(5).toList())).append(')');
            }
            sb.append('\n');
        }
        if (!beispiele.isEmpty()) {
            sb.append("\nBeispiele bereits richtig einsortierter Dokumente:\n");
            for (Lernbeispiel b : beispiele) {
                sb.append("[").append(b.art()).append("] ").append(b.text(), 0, Math.min(300, b.text().length()))
                        .append("\n");
            }
        }
        sb.append("\nDokument (aus der Texterkennung, kann Lesefehler enthalten):\n\"\"\"\n")
                .append(text, 0, Math.min(MAX_TEXT, text.length()))
                .append("\n\"\"\"\n\nGib art (Schlüssel aus der Liste), sicherheit (0 bis 1) und begruendung (ein kurzer Satz) an.");
        return sb.toString();
    }
}
