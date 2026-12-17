package de.hausakte.gehalt.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.gehalt.domain.Abrechnung;

import java.util.List;
import java.util.Optional;

public interface GehaltRepository {

    record Eintrag(DokumentId dokument, Abrechnung abrechnung) {
    }

    void speichern(DokumentId dokument, Abrechnung abrechnung);

    Optional<Abrechnung> finde(DokumentId dokument);

    /** Gemerkte Korrektur (vom Papier abgelesene Werte), falls vorhanden. */
    Optional<de.hausakte.gehalt.domain.Korrektur> korrektur(DokumentId dokument);

    /** {@code null} entfernt die Korrektur. */
    void korrekturSpeichern(DokumentId dokument, de.hausakte.gehalt.domain.Korrektur korrektur);

    /** Alle Abrechnungen, neuester Monat zuerst. */
    List<Eintrag> alle();
}
