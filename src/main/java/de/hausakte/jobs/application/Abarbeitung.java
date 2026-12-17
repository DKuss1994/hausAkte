package de.hausakte.jobs.application;

import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.jobs.domain.Job;
import de.hausakte.jobs.domain.Wiederholung;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Arbeitet die Warteschlange ab: ein Job nach dem anderen. */
public class Abarbeitung implements Warteschlange {

    private final JobRepository jobs;
    private final Map<String, JobBearbeiter> bearbeiter;
    private final Clock uhr;

    public Abarbeitung(JobRepository jobs, List<JobBearbeiter> bearbeiter, Clock uhr) {
        this.jobs = jobs;
        this.bearbeiter = bearbeiter.stream().collect(Collectors.toMap(JobBearbeiter::schritt, Function.identity()));
        this.uhr = uhr;
    }

    @Override
    public void einreihen(String schritt, UUID dokument, Prioritaet prioritaet) {
        jobs.einreihen(schritt, dokument, prioritaet, uhr.instant());
    }

    /** @return true, wenn ein Job bearbeitet wurde (erfolgreich oder nicht) */
    public boolean einenBearbeiten() {
        var naechster = jobs.naechstenUebernehmen(uhr.instant());
        if (naechster.isEmpty()) return false;
        Job job = naechster.get();
        JobBearbeiter zustaendig = bearbeiter.get(job.schritt());
        if (zustaendig == null) {
            jobs.speichern(job.fehlgeschlagen("Unbekannter Verarbeitungsschritt: " + job.schritt()));
            return true;
        }
        try {
            zustaendig.bearbeite(job.dokument());
            jobs.speichern(job.erledigt());
        } catch (Exception e) {
            String grund = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            Instant jetzt = uhr.instant();
            Wiederholung.naechsterVersuch(job.versuche(), jetzt).ifPresentOrElse(
                    wann -> jobs.speichern(job.spaeterErneut(wann, grund)),
                    () -> {
                        jobs.speichern(job.fehlgeschlagen(grund));
                        try {
                            zustaendig.endgueltigFehlgeschlagen(job.dokument(), grund);
                        } catch (RuntimeException egal) {
                            // z. B. Dokument inzwischen gelöscht – darf die übrige Abarbeitung nicht aufhalten
                        }
                    });
        }
        return true;
    }

    public int nachNeustartAufraeumen() {
        return jobs.unterbrocheneZuruecksetzen();
    }
}
