package de.hausakte.fristen.domain;

public enum Fristart {
    ZAHLUNG("Zahlung"), FRIST("Frist"), KUENDIGUNG("Kündigung"), TERMIN("Termin");

    private final String anzeige;

    Fristart(String anzeige) {
        this.anzeige = anzeige;
    }

    public String anzeige() {
        return anzeige;
    }
}
