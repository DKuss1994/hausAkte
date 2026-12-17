package de.hausakte.jobs.application;

import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.domain.Job;
import de.hausakte.jobs.domain.JobStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AbarbeitungTest {

    static class FakeJobs implements JobRepository {
        final List<Job> jobs = new ArrayList<>();

        @Override public boolean einreihen(String schritt, UUID dokument, Prioritaet prioritaet, Instant jetzt) {
            boolean offen = jobs.stream().anyMatch(j -> j.schritt().equals(schritt) && j.dokument().equals(dokument)
                    && (j.status() == JobStatus.WARTET || j.status() == JobStatus.LAEUFT));
            if (!offen) jobs.add(Job.neu(schritt, dokument, prioritaet.wert(), jetzt));
            return !offen;
        }
        @Override public Optional<Job> naechstenUebernehmen(Instant jetzt) {
            var naechster = jobs.stream().filter(j -> j.status() == JobStatus.WARTET && !j.nichtVor().isAfter(jetzt))
                    .max(Comparator.comparingInt(Job::prioritaet)).map(Job::gestartet);
            naechster.ifPresent(this::ersetzen);
            return naechster;
        }
        @Override public void speichern(Job job) { ersetzen(job); }
        @Override public int unterbrocheneZuruecksetzen() { return 0; }
        void ersetzen(Job job) { jobs.removeIf(j -> j.id().equals(job.id())); jobs.add(job); }
        Job einziger() { return jobs.getFirst(); }
    }

    static class FakeBearbeiter implements JobBearbeiter {
        final List<UUID> bearbeitet = new ArrayList<>();
        final List<String> endgueltig = new ArrayList<>();
        RuntimeException fehler;

        @Override public String schritt() { return "OCR"; }
        @Override public void bearbeite(UUID dokument) {
            if (fehler != null) throw fehler;
            bearbeitet.add(dokument);
        }
        @Override public void endgueltigFehlgeschlagen(UUID dokument, String grund) { endgueltig.add(grund); }
    }

    final Instant jetzt = Instant.parse("2026-12-15T10:00:00Z");
    final FakeJobs jobs = new FakeJobs();
    final FakeBearbeiter ocr = new FakeBearbeiter();
    final Abarbeitung abarbeitung = new Abarbeitung(jobs, List.of(ocr), Clock.fixed(jetzt, ZoneOffset.UTC));
    final UUID dokument = UUID.randomUUID();

    @Test
    void leere_warteschlange_meldet_nichts_zu_tun() {
        assertThat(abarbeitung.einenBearbeiten()).isFalse();
    }

    @Test
    void erfolgreicher_job_ist_danach_erledigt() {
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        assertThat(abarbeitung.einenBearbeiten()).isTrue();
        assertThat(ocr.bearbeitet).containsExactly(dokument);
        assertThat(jobs.einziger().status()).isEqualTo(JobStatus.ERLEDIGT);
    }

    @Test
    void doppeltes_einreihen_erzeugt_keinen_zweiten_job() {
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        assertThat(jobs.jobs).hasSize(1);
    }

    @Test
    void neue_dokumente_kommen_vor_nachverarbeitung() {
        var alt = UUID.randomUUID();
        abarbeitung.einreihen("OCR", alt, Prioritaet.NACHVERARBEITUNG);
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        abarbeitung.einenBearbeiten();
        assertThat(ocr.bearbeitet).containsExactly(dokument);
    }

    @Test
    void fehler_fuehrt_zu_spaeterem_neuen_versuch() {
        ocr.fehler = new IllegalStateException("Tesseract abgestürzt");
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        abarbeitung.einenBearbeiten();

        var job = jobs.einziger();
        assertThat(job.status()).isEqualTo(JobStatus.WARTET);
        assertThat(job.versuche()).isEqualTo(1);
        assertThat(job.nichtVor()).isAfter(jetzt);
        assertThat(job.fehler()).contains("Tesseract abgestürzt");
        assertThat(ocr.endgueltig).isEmpty();
    }

    @Test
    void nach_dem_dritten_fehler_wird_aufgegeben_und_gemeldet() {
        ocr.fehler = new IllegalStateException("kaputt");
        abarbeitung.einreihen("OCR", dokument, Prioritaet.NEU);
        for (int i = 0; i < 3; i++) {
            jobs.ersetzen(jobs.einziger().jetztFaellig(jetzt));
            abarbeitung.einenBearbeiten();
        }
        assertThat(jobs.einziger().status()).isEqualTo(JobStatus.FEHLGESCHLAGEN);
        assertThat(ocr.endgueltig).containsExactly("kaputt");
    }

    @Test
    void fehler_im_rueckruf_bricht_die_abarbeitung_nicht_ab() {
        var wackelig = new FakeBearbeiter() {
            @Override public void endgueltigFehlgeschlagen(UUID d, String grund) { throw new IllegalStateException("Dokument gibt es nicht"); }
        };
        wackelig.fehler = new IllegalStateException("kaputt");
        var mitWackeligem = new Abarbeitung(jobs, List.of(wackelig), Clock.fixed(jetzt, ZoneOffset.UTC));
        mitWackeligem.einreihen("OCR", dokument, Prioritaet.NEU);
        for (int i = 0; i < 3; i++) {
            jobs.ersetzen(jobs.einziger().jetztFaellig(jetzt));
            assertThat(mitWackeligem.einenBearbeiten()).isTrue();
        }
        assertThat(jobs.einziger().status()).isEqualTo(JobStatus.FEHLGESCHLAGEN);
    }

    @Test
    void unbekannter_schritt_schlaegt_sofort_fehl() {
        abarbeitung.einreihen("GIBTSNICHT", dokument, Prioritaet.NEU);
        abarbeitung.einenBearbeiten();
        assertThat(jobs.einziger().status()).isEqualTo(JobStatus.FEHLGESCHLAGEN);
    }
}
