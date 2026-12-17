package de.hausakte.processing.application;

import java.nio.file.Path;

@FunctionalInterface
public interface HeicWandler {
    void zuJpg(Path heic, Path ziel);
}
