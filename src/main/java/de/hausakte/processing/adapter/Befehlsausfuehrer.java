package de.hausakte.processing.adapter;

import java.time.Duration;
import java.util.List;

/** Führt ein Kommandozeilenwerkzeug aus (lokal im Container oder in Tests in einem Werkzeug-Container). */
public interface Befehlsausfuehrer {

    record Ergebnis(int exitCode, String ausgabe, String fehlerausgabe) {
        public Ergebnis erfolgreichOderFehler(List<String> befehl) {
            if (exitCode != 0) {
                String meldung = fehlerausgabe.isBlank() ? ausgabe : fehlerausgabe;
                throw new WerkzeugFehler(befehl.getFirst() + " ist fehlgeschlagen (Code " + exitCode + "): "
                        + meldung.strip().lines().reduce((a, b) -> b).orElse(""));
            }
            return this;
        }
    }

    Ergebnis ausfuehren(List<String> befehl, Duration zeitlimit);
}
