package de.hausakte.capture.application;

@FunctionalInterface
public interface Ereignisse {
    void veroeffentlichen(Object ereignis);
}
