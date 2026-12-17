package de.hausakte.archive.domain;

import java.util.List;

/** Ergebnis der Hintergrundverarbeitung; Pfade relativ zum Datenverzeichnis. */
public record Verarbeitung(String text, String pdfPfad, String vorschauPfad, List<String> warnungen, Double konfidenz,
                           String fehlergrund) {

    public static final Verarbeitung LEER = new Verarbeitung(null, null, null, List.of(), null, null);

    public Verarbeitung {
        warnungen = warnungen == null ? List.of() : List.copyOf(warnungen);
    }

    Verarbeitung mitFehler(String grund) {
        return new Verarbeitung(text, pdfPfad, vorschauPfad, warnungen, konfidenz, grund);
    }
}
