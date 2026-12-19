package de.hausakte.portal.adapter.web;

import de.hausakte.portal.domain.Sicherungsstand;
import de.hausakte.portal.domain.Sicherungsstatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

@Controller
class StartController {

    private final Path statusdatei;
    private final JsonMapper json;
    private final de.hausakte.fristen.Fristenuebersicht fristen;

    StartController(@Value("${hausakte.daten.verzeichnis}") Path daten, JsonMapper json, de.hausakte.fristen.Fristenuebersicht fristen) {
        this.fristen = fristen;
        this.statusdatei = daten.resolve("sicherung-status.json");
        this.json = json;
    }

    @GetMapping("/")
    String start(Model model) {
        model.addAttribute("sicherung", Sicherungsstand.bewerte(status(), pruefstatus("sicherung-pruefung.json"),
                pruefstatus("sicherung-probe.json"), Instant.now()));
        model.addAttribute("fristen", fristen.naechste(5));
        return "start";
    }

    private de.hausakte.portal.domain.Pruefstatus pruefstatus(String name) {
        Path datei = statusdatei.resolveSibling(name);
        try {
            if (!Files.exists(datei)) return null;
            JsonNode n = json.readTree(Files.readString(datei));
            return new de.hausakte.portal.domain.Pruefstatus(Instant.parse(n.get("zeit").asString()), n.get("erfolg").asBoolean(),
                    n.get("meldung").asString());
        } catch (Exception e) {
            return new de.hausakte.portal.domain.Pruefstatus(Instant.now(), false, "Statusdatei " + name + " ist unlesbar.");
        }
    }

    private Sicherungsstatus status() {
        try {
            if (!Files.exists(statusdatei)) return null;
            JsonNode n = json.readTree(Files.readString(statusdatei));
            return new Sicherungsstatus(Instant.parse(n.get("zeit").asString()), n.get("erfolg").asBoolean(),
                    n.get("meldung").asString(), n.get("lokal").asBoolean(),
                    n.hasNonNull("ziel") ? n.get("ziel").asString() : null,
                    n.hasNonNull("frei_gb") ? n.get("frei_gb").asLong() : null);
        } catch (Exception e) {
            return new Sicherungsstatus(Instant.now(), false, "Statusdatei der Sicherung ist unlesbar.", false);
        }
    }
}
