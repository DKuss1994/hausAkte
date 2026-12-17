package de.hausakte.jobs.application;

import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;

import java.time.Clock;
import java.util.UUID;

/** Nur das Einreihen – unabhängig von den Bearbeitern (die selbst wieder Arbeit einreihen dürfen). */
public class Einreihen implements Warteschlange {

    private final JobRepository jobs;
    private final Clock uhr;

    public Einreihen(JobRepository jobs, Clock uhr) {
        this.jobs = jobs;
        this.uhr = uhr;
    }

    @Override
    public void einreihen(String schritt, UUID dokument, Prioritaet prioritaet) {
        jobs.einreihen(schritt, dokument, prioritaet, uhr.instant());
    }
}
