package de.hausakte.archive;

import de.hausakte.shared.Pruefsumme;

import java.util.List;
import java.util.Optional;

/**
 * Öffentliche Schnittstelle des Moduls archive.
 * Sichtbarkeit: Alle angemeldeten Benutzer sehen alle Dokumente (ADR-0013).
 */
public interface Ablage {

    void anlegen(NeuesDokument dokument);

    Optional<DokumentId> findeNachPruefsumme(Pruefsumme pruefsumme);

    List<DokumentKurz> neueste(int anzahl);

    Optional<DokumentDetail> finde(DokumentId id);
}
