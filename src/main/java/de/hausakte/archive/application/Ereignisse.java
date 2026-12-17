package de.hausakte.archive.application;

@FunctionalInterface
public interface Ereignisse {
    void veroeffentlichen(Object ereignis);
}
