package de.hausakte.profile.adapter;

import de.hausakte.profile.application.DokumentartenSpeicher;
import de.hausakte.profile.application.DokumentartenVerwaltung;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

@Configuration
class ProfilKonfiguration {

    @Bean
    DokumentartenVerwaltung dokumentarten(DokumentartenSpeicher speicher) {
        return new DokumentartenVerwaltung(speicher, new SnakeYamlLeser(), ProfilKonfiguration::standard);
    }

    static String standard() {
        try {
            return new ClassPathResource("profile/dokumentarten.yaml").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
