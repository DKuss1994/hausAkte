package de.hausakte.jobs.domain;

import java.time.Instant;
import java.util.UUID;

public record Job(UUID id, String schritt, UUID dokument, int prioritaet, JobStatus status, int versuche,
                  Instant nichtVor, String fehler) {

    public static Job neu(String schritt, UUID dokument, int prioritaet, Instant jetzt) {
        return new Job(UUID.randomUUID(), schritt, dokument, prioritaet, JobStatus.WARTET, 0, jetzt, null);
    }

    public Job gestartet() {
        return new Job(id, schritt, dokument, prioritaet, JobStatus.LAEUFT, versuche + 1, nichtVor, fehler);
    }

    public Job erledigt() {
        return new Job(id, schritt, dokument, prioritaet, JobStatus.ERLEDIGT, versuche, nichtVor, null);
    }

    public Job spaeterErneut(Instant wann, String grund) {
        return new Job(id, schritt, dokument, prioritaet, JobStatus.WARTET, versuche, wann, grund);
    }

    public Job fehlgeschlagen(String grund) {
        return new Job(id, schritt, dokument, prioritaet, JobStatus.FEHLGESCHLAGEN, versuche, nichtVor, grund);
    }

    public Job jetztFaellig(Instant jetzt) {
        return new Job(id, schritt, dokument, prioritaet, status, versuche, jetzt, fehler);
    }
}
