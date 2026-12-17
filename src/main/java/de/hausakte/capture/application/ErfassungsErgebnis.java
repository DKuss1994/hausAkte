package de.hausakte.capture.application;

import de.hausakte.archive.DokumentId;

import java.util.Optional;

public record ErfassungsErgebnis(Art art, String dateiname, Optional<DokumentId> dokument,
                                 Optional<DokumentId> vorhandenes, String meldung) {

    public enum Art { GESPEICHERT, DUBLETTE, ABGELEHNT }

    static ErfassungsErgebnis gespeichert(String dateiname, DokumentId id) {
        return new ErfassungsErgebnis(Art.GESPEICHERT, dateiname, Optional.of(id), Optional.empty(),
                "Gespeichert – wird verarbeitet.");
    }

    static ErfassungsErgebnis dublette(String dateiname, DokumentId vorhandenes) {
        return new ErfassungsErgebnis(Art.DUBLETTE, dateiname, Optional.empty(), Optional.of(vorhandenes),
                "Diese Datei ist schon gespeichert.");
    }

    static ErfassungsErgebnis abgelehnt(String dateiname, String meldung) {
        return new ErfassungsErgebnis(Art.ABGELEHNT, dateiname, Optional.empty(), Optional.empty(), meldung);
    }
}
