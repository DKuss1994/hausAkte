package de.hausakte.dubletten.application;

import de.hausakte.dubletten.domain.Textvergleich;
import de.hausakte.jobs.JobBearbeiter;

import java.util.UUID;

/** Hintergrundschritt nach der OCR: gibt es dasselbe Schreiben schon? */
public class DublettenPruefen implements JobBearbeiter {

    public static final String SCHRITT = "DUBLETTEN";
    private final DublettenRepository repository;

    public DublettenPruefen(DublettenRepository repository) {
        this.repository = repository;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokument) {
        String text = repository.text(dokument);
        if (text == null || text.isBlank()) return;
        for (var k : repository.kandidaten(dokument, text.length())) {
            var e = Textvergleich.vergleiche(text, k.text());
            if (e.istDublette()) repository.merken(dokument, k.id(), e.aehnlichkeit());
        }
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // nichts zu tun
    }
}
