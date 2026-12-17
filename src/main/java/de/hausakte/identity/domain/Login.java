package de.hausakte.identity.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** Benutzername: klein geschrieben, nur einfache Zeichen. */
public record Login(String wert) {

    private static final Pattern ERLAUBT = Pattern.compile("[a-z0-9._-]{2,30}");

    public Login {
        wert = wert == null ? "" : wert.strip().toLowerCase(Locale.ROOT);
        if (!ERLAUBT.matcher(wert).matches()) {
            throw new IdentitaetsFehler("Der Benutzername darf nur Buchstaben a–z, Ziffern, Punkt, Minus und "
                    + "Unterstrich enthalten (2–30 Zeichen).");
        }
    }
}
