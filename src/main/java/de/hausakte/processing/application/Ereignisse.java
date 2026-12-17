package de.hausakte.processing.application;

@FunctionalInterface
public interface Ereignisse {
    void veroeffentlichen(Object ereignis);
}
