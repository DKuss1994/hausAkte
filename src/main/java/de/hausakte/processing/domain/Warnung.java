package de.hausakte.processing.domain;

public enum Warnung {
    UNSCHARF("Das Foto ist unscharf – Tabellen bitte neu aufnehmen."),
    ZU_DUNKEL("Das Foto ist zu dunkel – mehr Licht hilft der Erkennung."),
    UEBERBELICHTET("Das Foto ist überbelichtet – Spiegelungen oder Blitz vermeiden."),
    WENIG_KONTRAST("Das Foto ist sehr flau – Text hebt sich kaum ab.");

    private final String text;

    Warnung(String text) {
        this.text = text;
    }

    public String text() {
        return text;
    }
}
