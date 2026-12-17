package de.hausakte.archive.adapter.web;

import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.application.Ablagestruktur;
import de.hausakte.archive.application.Dateiablage;
import de.hausakte.archive.application.DokumentRepository;
import de.hausakte.archive.application.OrdnerRepository;
import de.hausakte.identity.Personen;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

@Configuration
class ArchivKonfiguration {

    @Bean
    AblageDienst ablage(DokumentRepository repository, ApplicationEventPublisher ereignisse,
                        @Value("${hausakte.daten.verzeichnis}") Path daten) {
        return new AblageDienst(repository, ereignisse::publishEvent, dateiablage(daten.toAbsolutePath().normalize()));
    }

    @Bean
    Ablagestruktur ablagestruktur(OrdnerRepository ordner, DokumentRepository dokumente) {
        return new Ablagestruktur(ordner, dokumente);
    }

    /** Beim ersten Start die Ordner-Grundstruktur anlegen – nach der Erst-Einrichtung der Personen. */
    @Bean
    ApplicationRunner grundstruktur(Ablagestruktur struktur, Personen personen) {
        return new GeordneterStart(Ordered.LOWEST_PRECEDENCE, () -> struktur.grundstrukturAnlegen(personen.alle().stream()
                .map(p -> new Ablagestruktur.Person(p.id(), p.name(), p.haushalt())).toList()));
    }

    record GeordneterStart(int order, Runnable arbeit) implements ApplicationRunner, Ordered {
        @Override
        public void run(ApplicationArguments args) {
            arbeit.run();
        }

        @Override
        public int getOrder() {
            return order;
        }
    }

    static Dateiablage dateiablage(Path daten) {
        return pfade -> {
            for (String relativ : pfade) {
                Path ziel = daten.resolve(relativ).normalize();
                if (!ziel.startsWith(daten) || ziel.equals(daten)) continue;
                try (Stream<Path> inhalt = Files.exists(ziel) ? Files.walk(ziel) : Stream.empty()) {
                    inhalt.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                } catch (IOException ignoriert) {
                    // best effort
                }
            }
        };
    }
}
