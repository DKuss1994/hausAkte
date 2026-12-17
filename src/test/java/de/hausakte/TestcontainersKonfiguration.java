package de.hausakte;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import de.hausakte.processing.adapter.Befehlsausfuehrer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Echte PostgreSQL-Datenbank für Integrationstests (gleiche Version wie in compose.yaml). */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersKonfiguration {

    /** OCR-Werkzeuge laufen in Tests im Werkzeug-Container statt lokal. */
    @Bean
    @Primary
    Befehlsausfuehrer werkzeugContainer() {
        return Werkzeuge.AUSFUEHRER;
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine");
    }
}
