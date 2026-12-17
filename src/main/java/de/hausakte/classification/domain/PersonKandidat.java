package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;

import java.util.List;

public record PersonKandidat(PersonId person, double punkte, List<String> gruende) {
}
