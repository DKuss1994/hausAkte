package de.hausakte.identity.domain;

public final class Passwortregel {

    public static final int MINDESTLAENGE = 10;

    private Passwortregel() {
    }

    public static void pruefe(String passwort) {
        if (passwort == null || passwort.length() < MINDESTLAENGE) {
            throw new IdentitaetsFehler("Das Passwort braucht mindestens " + MINDESTLAENGE + " Zeichen.");
        }
    }
}
