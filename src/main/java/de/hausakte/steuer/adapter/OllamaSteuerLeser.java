package de.hausakte.steuer.adapter;

import de.hausakte.steuer.application.SteuerbelegeSammeln;
import de.hausakte.steuer.domain.Steuerposten.Kategorie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Liest steuerlich relevante Beträge mit dem lokalen Sprachmodell (Ollama). Nichts verlässt den Rechner. */
class OllamaSteuerLeser implements SteuerbelegeSammeln.Leser {

    static final int MAX_TEXT = 6000;
    private static final String SYSTEM = "Du liest deutsche Belege für die Einkommensteuererklärung einer Familie. "
            + "Gib nur Beträge an, die wörtlich im Text stehen oder sich direkt daraus ergeben. Erfinde nichts. Antworte ausschließlich mit JSON.";

    static final Map<Kategorie, String> ANLEITUNG = Map.of(
            Kategorie.KINDERBETREUUNG, "Kinderbetreuungskosten (Elternbeitrag für Kita, Tagesmutter, OGS) – ohne Essensgeld/Verpflegung. "
                    + "Steht eine Jahressumme da, diese nehmen; sonst den genannten Betrag.",
            Kategorie.HAUSHALTSNAH, "In einer Nebenkosten-/Betriebskostenabrechnung ausgewiesene haushaltsnahe Dienstleistungen nach § 35a EStG "
                    + "(z. B. Hausmeister, Treppenhausreinigung, Gartenpflege, Winterdienst) – Anteil dieser Wohnung. Bei einer Rechnung: der Arbeitsanteil.",
            Kategorie.HANDWERKER, "Handwerkerleistungen nach § 35a EStG – nur Arbeits-, Lohn- und Fahrtkosten inklusive Umsatzsteuer, kein Material. "
                    + "In Nebenkostenabrechnungen der ausgewiesene Handwerkeranteil (z. B. Wartung, Reparatur, Schornsteinfeger).",
            Kategorie.KRANKHEIT, "Selbst bezahlte Krankheitskosten: Rechnungsbetrag, Zuzahlung oder Eigenanteil (nicht, was die Kasse zahlt).",
            Kategorie.SPENDE, "Betrag der Geldzuwendung laut Zuwendungsbestätigung.",
            Kategorie.LOHNERSATZ, "Ausgezahltes Elterngeld, Krankengeld oder Mutterschaftsgeld. Je Kalenderjahr einen eigenen Posten mit jahr "
                    + "(Summe der Monatsbeträge, die in diesem Jahr gezahlt werden).",
            Kategorie.GEWERKSCHAFT, "Gezahlter Gewerkschaftsbeitrag im Jahr.",
            Kategorie.EUER_AUSGABE, "Selbstständigkeit: Rechnung AN die Person = EUER_AUSGABE (Bruttobetrag); Rechnung, die die Person selbst "
                    + "gestellt hat = EUER_EINNAHME (Bruttobetrag).");

    private final URI basis;
    private final String modell;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    OllamaSteuerLeser(URI basis, String modell, JsonMapper json) {
        this.basis = basis;
        this.modell = modell;
        this.json = json;
    }

    @Override
    public List<SteuerbelegeSammeln.Gelesen> lies(SteuerbelegeSammeln.Beleg beleg, List<Kategorie> kategorien) {
        var erlaubt = new LinkedHashSet<>(kategorien);
        if (erlaubt.contains(Kategorie.EUER_AUSGABE)) erlaubt.add(Kategorie.EUER_EINNAHME);
        var anfrage = new LinkedHashMap<String, Object>();
        anfrage.put("model", modell);
        anfrage.put("stream", false);
        anfrage.put("format", Map.of("type", "object", "required", List.of("posten"), "properties", Map.of("posten", Map.of(
                "type", "array", "items", Map.of("type", "object", "required", List.of("kategorie", "betrag", "jahr", "beschreibung"),
                        "properties", Map.of(
                                "kategorie", Map.of("type", "string", "enum", erlaubt.stream().map(Enum::name).toList()),
                                "betrag", Map.of("type", "number"),
                                "jahr", Map.of("type", "integer"),
                                "beschreibung", Map.of("type", "string")))))));
        anfrage.put("options", Map.of("temperature", 0, "num_ctx", 6144));
        anfrage.put("messages", List.of(Map.of("role", "system", "content", SYSTEM), Map.of("role", "user", "content", prompt(beleg, kategorien))));

        JsonNode inhalt = senden(anfrage);
        var ergebnis = new ArrayList<SteuerbelegeSammeln.Gelesen>();
        for (JsonNode p : inhalt.path("posten")) {
            try {
                Kategorie k = Kategorie.valueOf(p.path("kategorie").asString());
                long cent = Math.round(p.path("betrag").asDouble() * 100);
                int jahr = p.path("jahr").asInt();
                String text = p.path("beschreibung").asString("");
                ergebnis.add(new SteuerbelegeSammeln.Gelesen(k, cent, jahr >= 2000 && jahr <= 2100 ? jahr : null,
                        text.length() > 200 ? text.substring(0, 200) : text));
            } catch (IllegalArgumentException ignoriert) {
                // unbekannte Kategorie
            }
        }
        return ergebnis;
    }

    static String prompt(SteuerbelegeSammeln.Beleg b, List<Kategorie> kategorien) {
        var sb = new StringBuilder("Gesucht (nur diese Kategorien):\n");
        for (Kategorie k : kategorien) sb.append("- ").append(k == Kategorie.EUER_AUSGABE ? "EUER_AUSGABE / EUER_EINNAHME" : k.name())
                .append(": ").append(ANLEITUNG.get(k)).append('\n');
        sb.append("\nDokumentdatum: ").append(b.datum() != null ? b.datum() : b.erfasst()).append('\n');
        sb.append("\nText (aus der Texterkennung, kann Lesefehler enthalten):\n\"\"\"\n")
                .append(b.text(), 0, Math.min(MAX_TEXT, b.text().length()))
                .append("\n\"\"\"\n\nGib posten als Liste an: kategorie, betrag (Euro als Zahl, z. B. 123.45), jahr (Kalenderjahr der Zahlung bzw. "
                        + "des Zeitraums) und beschreibung (ein kurzer Satz, z. B. „Elternbeitrag Kita Januar–Dezember“). "
                        + "Steht kein passender Betrag im Text, gib eine leere Liste zurück.");
        return sb.toString();
    }

    private JsonNode senden(Map<String, Object> anfrage) {
        try {
            HttpResponse<String> antwort = http.send(HttpRequest.newBuilder(basis.resolve("/api/chat")).timeout(Duration.ofMinutes(10))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(anfrage), StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (antwort.statusCode() != 200) throw new IllegalStateException("Ollama antwortet mit " + antwort.statusCode());
            return json.readTree(json.readTree(antwort.body()).path("message").path("content").asString());
        } catch (IOException e) {
            throw new IllegalStateException("Sprachmodell nicht erreichbar: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("unterbrochen", e);
        }
    }
}
