package de.hausakte.jobs;

public enum Prioritaet {
    /** Neue Dokumente zuerst. */
    NEU(10),
    NACHVERARBEITUNG(5);

    private final int wert;

    Prioritaet(int wert) {
        this.wert = wert;
    }

    public int wert() {
        return wert;
    }
}
