package de.hausakte.archive;

import de.hausakte.identity.PersonId;

import java.time.LocalDate;
import java.util.Set;

/** Öffentliche Schnittstelle: Ein Dokument einer Art, Personen und einem Ordner (nach Vorlage) zuordnen. */
public interface Einsortierung {

    /**
     * @param zielVorlage z. B. „{person}/Arbeit/Gehaltsabrechnungen/{jahr}“
     * @param hauptperson die Person, deren Ordner „{person}“ meint ({@code null} = unbekannt → „Unsortiert“)
     */
    void einsortieren(DokumentId dokument, String art, String zielVorlage, Set<PersonId> personen, PersonId hauptperson,
                      String hauptpersonName, LocalDate datum);

    /** Papier, das weg kann (z. B. Werbung): erkannt, aber nicht abgelegt. */
    void alsKannWeg(DokumentId dokument, String art);
}
