package de.hausakte.buchhaltung;

import de.hausakte.identity.PersonId;

import java.util.Map;

/** Öffentliche Schnittstelle: Gewinn aus dem EÜR-Journal je Person und Jahr (Einnahmen − Ausgaben, in Cent). */
public interface Gewinne {
    Map<PersonId, Long> gewinn(int jahr);
}
