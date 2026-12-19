package de.hausakte.buchhaltung.domain;

/** Fortlaufende Rechnungsnummer je Jahr: 2026-001, 2026-002 … (lückenlos, einmalig). */
public final class Rechnungsnummer {

    private Rechnungsnummer() {
    }

    public static String format(int jahr, int laufend) {
        if (laufend < 1) throw new IllegalArgumentException("Laufende Nummer ab 1");
        return jahr + "-" + String.format("%03d", laufend);
    }
}
