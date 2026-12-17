package de.hausakte.capture.domain;

public class ZipAbgelehnt extends RuntimeException {
    public ZipAbgelehnt(String meldung) {
        super(meldung);
    }
}
