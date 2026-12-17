package de.hausakte.jobs;

import java.util.UUID;

/** Öffentliche Schnittstelle: Arbeit für ein Dokument einreihen. Doppelt Eingereihtes wird ignoriert. */
public interface Warteschlange {
    void einreihen(String schritt, UUID dokument, Prioritaet prioritaet);
}
