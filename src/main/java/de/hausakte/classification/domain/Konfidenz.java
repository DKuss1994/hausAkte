package de.hausakte.classification.domain;

/** Sicherheit einer Erkennung zwischen 0 und 1. */
public record Konfidenz(double wert) {

    public static final double AUTOMATISCH = 0.85;
    public static final double BESTAETIGEN = 0.60;
    public static final Konfidenz KEINE = new Konfidenz(0);
    public static final Konfidenz VOLL = new Konfidenz(1);

    public enum Stufe { AUTOMATISCH, BESTAETIGEN, KLAEREN }

    public Konfidenz {
        if (wert < 0 || wert > 1 || Double.isNaN(wert)) throw new IllegalArgumentException("Konfidenz muss zwischen 0 und 1 liegen.");
    }

    /** Aus Punkten: mehr Treffer → sicherer; ein starker Zweiter senkt die Sicherheit. */
    static Konfidenz ausPunkten(double beste, double zweite) {
        if (beste <= 0) return KEINE;
        double basis = 1 - Math.exp(-beste / 1.5);
        double abstand = (beste - Math.max(0, zweite)) / beste;
        return new Konfidenz(Math.round(basis * (0.5 + 0.5 * abstand) * 1000) / 1000.0);
    }

    public Stufe stufe() {
        return wert >= AUTOMATISCH ? Stufe.AUTOMATISCH : wert >= BESTAETIGEN ? Stufe.BESTAETIGEN : Stufe.KLAEREN;
    }

    public String prozent() {
        return Math.round(wert * 100) + " %";
    }

    static Konfidenz min(Konfidenz a, Konfidenz b) {
        return a.wert <= b.wert ? a : b;
    }
}
