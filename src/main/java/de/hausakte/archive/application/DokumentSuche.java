package de.hausakte.archive.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.domain.Status;
import de.hausakte.archive.domain.Suchanfrage;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Port: Volltextsuche mit Filtern. */
public interface DokumentSuche {

    /** @param ausschnitt Textausschnitt, Treffer zwischen \u0001 und \u0002 (siehe {@link Suchanfrage#ausschnittAlsHtml}) */
    record Treffer(DokumentId id, String titel, String ausschnitt, LocalDate datum, String art, Status status, boolean hatVorschau,
                   Instant erfasst) {
    }

    /** @param ordner der gewählte Ordner samt Unterordnern (leer = kein Ordnerfilter) */
    List<Treffer> suche(Suchanfrage anfrage, List<OrdnerId> ordner, int hoechstens);

    /** Alle abgelegten Dokumente (ohne „kann weg“) in Kurzform – für die Baum-Übersicht und die Inventarliste. */
    record Bestand(DokumentId id, String titel, OrdnerId ordner, String art, Status status, LocalDate datum,
                   java.util.Set<de.hausakte.identity.PersonId> personen, Integer jahrImText) {
    }

    List<Bestand> bestand();
}
