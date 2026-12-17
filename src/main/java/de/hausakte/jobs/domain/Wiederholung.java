package de.hausakte.jobs.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Nach einem Fehler: später erneut versuchen, insgesamt höchstens drei Versuche. */
public final class Wiederholung {

    static final List<Duration> WARTEZEITEN = List.of(Duration.ofMinutes(1), Duration.ofMinutes(10));

    private Wiederholung() {
    }

    /** @param bisherigeVersuche Anzahl der Versuche einschließlich des gerade fehlgeschlagenen */
    public static Optional<Instant> naechsterVersuch(int bisherigeVersuche, Instant jetzt) {
        if (bisherigeVersuche > WARTEZEITEN.size()) return Optional.empty();
        return Optional.of(jetzt.plus(WARTEZEITEN.get(bisherigeVersuche - 1)));
    }
}
