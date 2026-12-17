package de.hausakte.classification.adapter;

import com.sun.net.httpserver.HttpServer;
import de.hausakte.classification.application.Lernbeispiel;
import de.hausakte.classification.application.Sprachmodell;
import de.hausakte.classification.domain.ErkennungTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OllamaSprachmodellTest {

    HttpServer server;
    String anfrage;

    URI starte(int status, String antwort) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", ex -> {
            anfrage = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] b = antwort.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stoppen() {
        if (server != null) server.stop(0);
    }

    OllamaSprachmodell modell(URI url) {
        return new OllamaSprachmodell(url, "qwen2.5:7b-instruct", JsonMapper.builder().build(), Duration.ofSeconds(5));
    }

    @Test
    void fragt_mit_json_schema_und_liest_die_antwort() throws Exception {
        URI url = starte(200, """
                {"message":{"role":"assistant","content":"{\\"art\\":\\"versicherung\\",\\"sicherheit\\":0.82,\\"begruendung\\":\\"Police und Beitrag\\"}"}}""");

        var v = modell(url).einordnen("Ihre Police für 2027", ErkennungTest.ARTEN,
                List.of(new Lernbeispiel("x", "versicherung", "Versicherungsschein Hausrat")));

        assertThat(v).contains(new Sprachmodell.Vorschlag("versicherung", 0.82, "Police und Beitrag"));
        assertThat(anfrage).contains("\"model\":\"qwen2.5:7b-instruct\"", "\"stream\":false", "\"temperature\":0",
                "\"enum\":[\"dienstplan\"", "Ihre Police für 2027", "Versicherungsschein Hausrat");
    }

    @Test
    void unbrauchbare_antwort_ergibt_keinen_vorschlag() throws Exception {
        URI url = starte(200, "{\"message\":{\"content\":\"Ich glaube, das ist eine Versicherung.\"}}");
        assertThat(modell(url).einordnen("text", ErkennungTest.ARTEN, List.of())).isEmpty();
    }

    @Test
    void fehlendes_modell_oder_kein_server_bedeutet_nicht_erreichbar() throws Exception {
        URI url = starte(404, "{\"error\":\"model 'qwen2.5:7b-instruct' not found\"}");
        assertThatThrownBy(() -> modell(url).einordnen("text", ErkennungTest.ARTEN, List.of()))
                .isInstanceOf(Sprachmodell.NichtErreichbar.class).hasMessageContaining("not found");
        server.stop(0);
        server = null;
        assertThatThrownBy(() -> modell(URI.create("http://127.0.0.1:1")).einordnen("text", ErkennungTest.ARTEN, List.of()))
                .isInstanceOf(Sprachmodell.NichtErreichbar.class);
    }

    @Test
    void fasst_zusammen() throws Exception {
        URI url = starte(200, """
                {"message":{"content":"{\\"kurz\\":\\"Jahresabrechnung Strom mit Guthaben.\\",\\"punkte\\":[\\"Guthaben 112,40 €\\",\\"Abschlag ab Dezember 78 €\\"]}"}}""");
        var z = modell(url).zusammenfassen("Jahresabrechnung Strom ... Guthaben 112,40 Euro");
        assertThat(z).hasValueSatisfying(x -> {
            assertThat(x.kurz()).isEqualTo("Jahresabrechnung Strom mit Guthaben.");
            assertThat(x.punkte()).containsExactly("Guthaben 112,40 €", "Abschlag ab Dezember 78 €");
        });
        assertThat(anfrage).contains("\"punkte\"", "Guthaben 112,40 Euro");
    }
}
