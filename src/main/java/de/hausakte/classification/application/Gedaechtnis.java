package de.hausakte.classification.application;

import de.hausakte.identity.PersonId;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Was die Erkennung aus Antworten gelernt hat. */
public interface Gedaechtnis {
    Map<PersonId, List<String>> nummern();

    void nummerMerken(PersonId person, String nummer);

    void beispielMerken(Lernbeispiel beispiel);

    List<Lernbeispiel> beispiele();

    /** Kennzeichen, die im Archiv bei vielen Arten vorkommen (z. B. die eigene IBAN) – sie zeigen keinen Absender an. */
    default Set<String> allgemeineKennzeichen() {
        return Set.of();
    }
}
