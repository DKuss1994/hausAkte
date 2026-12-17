package de.hausakte.jobs.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.application.JobRepository;
import de.hausakte.jobs.domain.JobStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcJobRepositoryIT extends IntegrationsTest {

    @Autowired JobRepository jobs;
    @Autowired JdbcClient jdbc;
    @Autowired TransactionTemplate transaktion;
    final Instant jetzt = Instant.now();

    @BeforeEach
    void leeren() {
        jdbc.sql("delete from job").update();
    }

    @Test
    void doppelt_eingereiht_ergibt_einen_offenen_job() {
        var dokument = UUID.randomUUID();
        assertThat(jobs.einreihen("OCR", dokument, Prioritaet.NEU, jetzt)).isTrue();
        assertThat(jobs.einreihen("OCR", dokument, Prioritaet.NEU, jetzt)).isFalse();
        assertThat(jdbc.sql("select count(*) from job").query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void erledigter_job_darf_erneut_eingereiht_werden() {
        var dokument = UUID.randomUUID();
        jobs.einreihen("OCR", dokument, Prioritaet.NEU, jetzt);
        jobs.speichern(jobs.naechstenUebernehmen(jetzt).orElseThrow().erledigt());
        assertThat(jobs.einreihen("OCR", dokument, Prioritaet.NEU, jetzt)).isTrue();
    }

    @Test
    void wichtigster_faelliger_job_zuerst_und_wird_als_laufend_markiert() {
        var nachher = UUID.randomUUID();
        var neu = UUID.randomUUID();
        var spaeter = UUID.randomUUID();
        jobs.einreihen("OCR", nachher, Prioritaet.NACHVERARBEITUNG, jetzt);
        jobs.einreihen("OCR", neu, Prioritaet.NEU, jetzt);
        jobs.einreihen("OCR", spaeter, Prioritaet.NEU, jetzt.plus(Duration.ofHours(1)));

        var job = jobs.naechstenUebernehmen(jetzt).orElseThrow();
        assertThat(job.dokument()).isEqualTo(neu);
        assertThat(job.status()).isEqualTo(JobStatus.LAEUFT);
        assertThat(job.versuche()).isEqualTo(1);
        assertThat(jobs.naechstenUebernehmen(jetzt).orElseThrow().dokument()).isEqualTo(nachher);
        assertThat(jobs.naechstenUebernehmen(jetzt)).as("der spätere ist noch nicht fällig").isEmpty();
    }

    @Test
    void zwei_arbeiter_bekommen_nie_denselben_job() throws Exception {
        jobs.einreihen("OCR", UUID.randomUUID(), Prioritaet.NEU, jetzt);
        jobs.einreihen("OCR", UUID.randomUUID(), Prioritaet.NEU, jetzt);
        var beideDrin = new CountDownLatch(2);
        Runnable arbeiter = () -> transaktion.executeWithoutResult(s -> {
            jobs.naechstenUebernehmen(jetzt);
            beideDrin.countDown();
            try {
                beideDrin.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        CompletableFuture.allOf(CompletableFuture.runAsync(arbeiter), CompletableFuture.runAsync(arbeiter)).get();

        assertThat(jdbc.sql("select count(*) from job where status = 'LAEUFT' and versuche = 1").query(Integer.class).single())
                .isEqualTo(2);
    }

    @Test
    void nach_absturz_laufen_unterbrochene_jobs_wieder_an() {
        jobs.einreihen("OCR", UUID.randomUUID(), Prioritaet.NEU, jetzt);
        jobs.naechstenUebernehmen(jetzt);
        assertThat(jobs.unterbrocheneZuruecksetzen()).isEqualTo(1);
        assertThat(jobs.naechstenUebernehmen(jetzt)).isPresent();
    }
}
