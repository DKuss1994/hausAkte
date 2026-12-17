package de.hausakte.capture.adapter.web;

import de.hausakte.archive.Ablage;
import de.hausakte.capture.adapter.DateisystemSpeicher;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.capture.application.Transaktion;
import de.hausakte.capture.domain.ZipGrenzen;
import de.hausakte.identity.Personen;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.time.Clock;
import java.util.function.Supplier;

@Configuration
class ErfassungsKonfiguration {

    @Bean
    ErfassungsDienst erfassungsDienst(@Value("${hausakte.daten.verzeichnis}") Path daten, Ablage ablage,
                                      ApplicationEventPublisher ereignisse, TransactionTemplate transaktionen,
                                      Personen personen) {
        Transaktion transaktion = new Transaktion() {
            @Override
            public <T> T ausfuehren(Supplier<T> arbeit) {
                return transaktionen.execute(status -> arbeit.get());
            }
        };
        return new ErfassungsDienst(new DateisystemSpeicher(daten), ablage, ereignisse::publishEvent, transaktion,
                personen::existiert, ZipGrenzen.STANDARD, Clock.systemUTC());
    }
}
