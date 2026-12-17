package de.hausakte.capture.application;

/** Vom {@link OriginalSpeicher} geworfen, wenn eine Datei die erlaubte Größe überschreitet. */
public class DateiZuGross extends RuntimeException {
    public DateiZuGross(String meldung) {
        super(meldung);
    }
}
