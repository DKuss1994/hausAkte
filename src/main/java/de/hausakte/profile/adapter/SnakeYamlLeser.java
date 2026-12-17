package de.hausakte.profile.adapter;

import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.application.YamlLeser;
import de.hausakte.profile.domain.ProfilFehler;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Liest die Dokumentarten-Liste sicher (nur einfache Typen, keine Objekt-Erzeugung aus YAML). */
class SnakeYamlLeser implements YamlLeser {

    private static final Set<String> BEKANNT = Set.of("schluessel", "name", "schluesselwoerter", "ausschluss", "ziel", "kann_weg",
            "standard_person", "steuer", "aufbewahrung_jahre");

    @Override
    public List<Dokumentart> lesen(String yaml) {
        Object daten;
        try {
            daten = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            throw new ProfilFehler("Das YAML ist fehlerhaft: " + e.getMessage().lines().findFirst().orElse(""));
        }
        if (!(daten instanceof List<?> liste)) throw new ProfilFehler("Erwartet wird eine Liste von Dokumentarten (Zeilen mit „- schluessel: …“).");
        var arten = new ArrayList<Dokumentart>();
        for (Object eintrag : liste) {
            if (!(eintrag instanceof Map<?, ?> m)) throw new ProfilFehler("Jeder Eintrag muss „schluessel: …“, „name: …“ usw. enthalten.");
            for (Object k : m.keySet()) {
                if (!BEKANNT.contains(String.valueOf(k))) throw new ProfilFehler("Unbekanntes Feld „" + k + "“.");
            }
            arten.add(new Dokumentart(text(m.get("schluessel")), text(m.get("name")), liste(m.get("schluesselwoerter")),
                    liste(m.get("ausschluss")), text(m.get("ziel")), Boolean.TRUE.equals(m.get("kann_weg")),
                    text(m.get("standard_person")),
                    m.containsKey("steuer") ? Boolean.TRUE.equals(m.get("steuer")) : Dokumentart.standardSteuer(text(m.get("schluessel"))),
                    m.containsKey("aufbewahrung_jahre") ? jahre(m.get("aufbewahrung_jahre"))
                            : Dokumentart.standardJahre(text(m.get("schluessel")))));
        }
        return arten;
    }

    private static String text(Object o) {
        return o == null ? null : String.valueOf(o).strip();
    }

    private static List<String> liste(Object o) {
        if (o == null) return List.of();
        if (o instanceof List<?> l) return l.stream().map(x -> String.valueOf(x).strip()).toList();
        return List.of(String.valueOf(o).strip());
    }

    /** Zahl oder „dauerhaft“ (bzw. leer) = dauerhaft. */
    private static Integer jahre(Object wert) {
        if (wert instanceof Number n) return n.intValue();
        if (wert == null || "dauerhaft".equalsIgnoreCase(String.valueOf(wert).strip())) return null;
        throw new de.hausakte.profile.domain.ProfilFehler("aufbewahrung_jahre muss eine Zahl oder „dauerhaft“ sein, nicht „" + wert + "“.");
    }
}
