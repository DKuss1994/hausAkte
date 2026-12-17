package de.hausakte;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 100 % lokal: Keine Vorlage und keine statische Datei darf etwas aus dem Internet laden (keine CDNs). */
class NurLokaleRessourcenTest {

    private static final Pattern EXTERNE_URL =
            Pattern.compile("(src|href|url|action)\\s*[=(]\\s*[\"']?\\s*(https?:)?//", Pattern.CASE_INSENSITIVE);

    @Test
    void vorlagen_und_assets_laden_nichts_von_aussen() throws IOException {
        List<String> verstoesse;
        try (Stream<Path> dateien = Stream.concat(
                Files.walk(Path.of("src/main/resources/templates")),
                Files.walk(Path.of("src/main/resources/static")))) {
            verstoesse = dateien.filter(Files::isRegularFile)
                    .filter(p -> p.toString().matches(".*\\.(html|css|js|json|webmanifest)$"))
                    .filter(this::enthaeltExterneUrl)
                    .map(Path::toString)
                    .toList();
        }
        assertThat(verstoesse).as("Dateien mit externen URLs").isEmpty();
    }

    private boolean enthaeltExterneUrl(Path datei) {
        try {
            return EXTERNE_URL.matcher(Files.readString(datei)).find();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
