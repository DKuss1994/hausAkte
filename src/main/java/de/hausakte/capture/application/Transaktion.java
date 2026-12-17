package de.hausakte.capture.application;

import java.util.function.Supplier;

public interface Transaktion {
    <T> T ausfuehren(Supplier<T> arbeit);
}
