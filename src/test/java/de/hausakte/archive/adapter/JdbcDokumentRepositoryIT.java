package de.hausakte.archive.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.DokumentRepository;
import de.hausakte.archive.domain.Dokument;
import de.hausakte.archive.domain.Original;
import de.hausakte.archive.domain.Status;
import de.hausakte.identity.Personen;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcDokumentRepositoryIT extends IntegrationsTest {

    @Autowired DokumentRepository repository;
    @Autowired Personen personen;

    Dokument dokument(Instant zeit) {
        var summe = Pruefsumme.von(UUID.randomUUID().toString().getBytes());
        var original = new Original(1, "plan.jpg", Dateiformat.JPG, 4711, summe, "originals/2026/12/" + UUID.randomUUID() + "-1.jpg");
        var person = personen.alle().getFirst().id();
        return Dokument.erfasst(DokumentId.neu(), "Dienstplan", Set.of(person), zeit, "daniel", List.of(original));
    }

    @Test
    void speichert_und_laedt_dokument_vollstaendig() {
        var dokument = dokument(Instant.now().truncatedTo(ChronoUnit.MICROS));
        repository.speichern(dokument);

        assertThat(repository.finde(dokument.id())).hasValue(dokument);
        assertThat(repository.finde(dokument.id()).orElseThrow().status()).isEqualTo(Status.WARTET);
    }

    @Test
    void findet_dokument_ueber_die_pruefsumme_des_originals() {
        var dokument = dokument(Instant.now());
        repository.speichern(dokument);

        assertThat(repository.findeNachPruefsumme(dokument.originale().getFirst().pruefsumme())).contains(dokument.id());
        assertThat(repository.findeNachPruefsumme(Pruefsumme.von(new byte[]{42}))).isEmpty();
    }

    @Test
    void neueste_zuerst() {
        var alt = dokument(Instant.parse("2020-01-01T00:00:00Z"));
        var neu = dokument(Instant.parse("2099-01-01T00:00:00Z"));
        repository.speichern(alt);
        repository.speichern(neu);

        assertThat(repository.neueste(1)).extracting(Dokument::id).containsExactly(neu.id());
    }
}
