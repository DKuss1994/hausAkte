package de.hausakte.archive.domain;

/** Verarbeitungsstatus eines Dokuments. */
public enum Status {
    WARTET("wartet"),
    LAEUFT("läuft"),
    KLAERUNG_NOETIG("Klärung nötig"),
    BITTE_BESTAETIGEN("bitte bestätigen"),
    FERTIG("fertig"),
    FEHLER("Fehler");

    private final String anzeige;

    Status(String anzeige) {
        this.anzeige = anzeige;
    }

    public String anzeige() {
        return anzeige;
    }
}
