package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;

import java.util.List;

/** Was eine Person in Dokumenten erkennbar macht: Name und gelernte Nummern (Kunden-, Personal-, Versichertennummer …). */
public record PersonMerkmale(PersonId person, String name, boolean haushalt, List<String> nummern) {
    public PersonMerkmale {
        nummern = nummern == null ? List.of() : List.copyOf(nummern);
    }
}
