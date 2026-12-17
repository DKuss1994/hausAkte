package de.hausakte.dienstplan.domain;

/** @param blockierend {@code true}, wenn der Plan deshalb nicht als sicher gelten kann */
public record Hinweis(String text, boolean blockierend) {
}
