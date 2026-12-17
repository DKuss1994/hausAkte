package de.hausakte;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;

/** Gemeinsame Basis: ein Spring-Kontext, eine PostgreSQL (Testcontainers), ein temporäres Datenverzeichnis. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersKonfiguration.class)
public abstract class IntegrationsTest {

    protected static final String ADMIN_PASSWORT = "geheim-im-test";
    protected static final Path DATEN;

    static {
        DATEN = Werkzeuge.ordner("daten"); // im Werkzeug-Container unter gleichem Pfad sichtbar
    }

    @DynamicPropertySource
    static void eigenschaften(DynamicPropertyRegistry registry) {
        registry.add("hausakte.daten.verzeichnis", DATEN::toString);
        registry.add("hausakte.jobs.arbeiter-aktiv", () -> "false");
        registry.add("hausakte.llm.aktiv", () -> "false");
        registry.add("hausakte.inbox.aktiv", () -> "false"); // Tests holen den Eingangsordner selbst ab // Tests laufen ohne Ollama (Regeln und Ähnlichkeit) // Tests stoßen die Abarbeitung selbst an
        registry.add("hausakte.erst-einrichtung.admin-login", () -> "daniel");
        registry.add("hausakte.erst-einrichtung.admin-passwort", () -> ADMIN_PASSWORT);
        registry.add("hausakte.erst-einrichtung.admin-name", () -> "Daniel Test");
        registry.add("hausakte.erst-einrichtung.weitere-personen", () -> "Mia Test,Emil Test");
    }
}
