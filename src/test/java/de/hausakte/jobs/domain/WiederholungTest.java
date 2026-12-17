package de.hausakte.jobs.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class WiederholungTest {

    final Instant jetzt = Instant.parse("2026-12-15T10:00:00Z");

    @Test
    void wartet_nach_fehlern_immer_laenger() {
        assertThat(Wiederholung.naechsterVersuch(1, jetzt)).contains(jetzt.plus(Duration.ofMinutes(1)));
        assertThat(Wiederholung.naechsterVersuch(2, jetzt)).contains(jetzt.plus(Duration.ofMinutes(10)));
    }

    @Test
    void gibt_nach_drei_versuchen_auf() {
        assertThat(Wiederholung.naechsterVersuch(3, jetzt)).isEmpty();
    }
}
