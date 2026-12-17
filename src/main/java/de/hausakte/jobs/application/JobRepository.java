package de.hausakte.jobs.application;

import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.domain.Job;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface JobRepository {

    /** @return false, wenn für Schritt und Dokument schon ein offener Job existiert */
    boolean einreihen(String schritt, UUID dokument, Prioritaet prioritaet, Instant jetzt);

    /** Nimmt den wichtigsten fälligen Job und setzt ihn auf LAEUFT (sicher bei mehreren Arbeitern). */
    Optional<Job> naechstenUebernehmen(Instant jetzt);

    void speichern(Job job);

    /** Nach einem Absturz: Jobs, die noch auf LAEUFT stehen, wieder auf WARTET setzen. */
    int unterbrocheneZuruecksetzen();
}
