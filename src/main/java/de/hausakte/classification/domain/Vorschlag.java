package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;

/** Eine Antwortmöglichkeit in der Klärungs-Inbox. */
public record Vorschlag(String art, PersonId person, String text) {
}
