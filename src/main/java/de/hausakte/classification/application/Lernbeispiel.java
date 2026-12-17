package de.hausakte.classification.application;

import de.hausakte.classification.domain.Absender;
import de.hausakte.identity.PersonId;

import java.util.Set;

/**
 * Ein von Hand bestätigtes Dokument – Grundlage für die Ähnlichkeitsstufe und Few-Shot.
 *
 * @param text     Textausschnitt (Anfang des Dokuments)
 * @param person   Hauptperson, falls bekannt
 * @param absender Absender-Kennzeichen aus dem ganzen Text (siehe {@link Absender})
 */
public record Lernbeispiel(String quelle, String art, String text, PersonId person, Set<String> absender) {

    public static final int AUSSCHNITT = 1500;

    public Lernbeispiel {
        absender = absender == null ? Set.of() : Set.copyOf(absender);
    }

    /** Absender-Kennzeichen aus dem Ausschnitt, ohne Person. */
    public Lernbeispiel(String quelle, String art, String text) {
        this(quelle, art, text, null, Absender.kennzeichen(text));
    }

    /** Aus dem ganzen Text eines bestätigten Dokuments. */
    public static Lernbeispiel aus(String quelle, String art, String volltext, PersonId person) {
        String text = volltext == null ? "" : volltext;
        return new Lernbeispiel(quelle, art, text.substring(0, Math.min(AUSSCHNITT, text.length())), person, Absender.kennzeichen(text));
    }
}
