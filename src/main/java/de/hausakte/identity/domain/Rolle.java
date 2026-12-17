package de.hausakte.identity.domain;

public enum Rolle {
    ADMIN("Admin"),
    MITGLIED("Mitglied");

    private final String anzeige;

    Rolle(String anzeige) {
        this.anzeige = anzeige;
    }

    public String anzeige() {
        return anzeige;
    }
}
