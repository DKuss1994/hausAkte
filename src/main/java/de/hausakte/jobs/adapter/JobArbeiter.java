package de.hausakte.jobs.adapter;

import de.hausakte.jobs.application.Abarbeitung;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Arbeitet die Warteschlange im Hintergrund ab – immer nur ein Job gleichzeitig, damit der Rechner nicht überlastet. */
@Component
@ConditionalOnProperty(name = "hausakte.jobs.arbeiter-aktiv", havingValue = "true", matchIfMissing = true)
class JobArbeiter {

    private static final Logger LOG = LoggerFactory.getLogger(JobArbeiter.class);
    private final Abarbeitung abarbeitung;

    JobArbeiter(Abarbeitung abarbeitung) {
        this.abarbeitung = abarbeitung;
    }

    @EventListener(ApplicationReadyEvent.class)
    void nachDemStart() {
        int zurueckgesetzt = abarbeitung.nachNeustartAufraeumen();
        if (zurueckgesetzt > 0) LOG.info("{} unterbrochene Jobs werden erneut bearbeitet.", zurueckgesetzt);
    }

    @Scheduled(fixedDelayString = "${hausakte.jobs.intervall:5s}", initialDelayString = "10s")
    void abarbeiten() {
        while (abarbeitung.einenBearbeiten()) {
            // nächster Job
        }
    }
}
