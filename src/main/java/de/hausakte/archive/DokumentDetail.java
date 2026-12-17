package de.hausakte.archive;

import de.hausakte.identity.PersonId;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public record DokumentDetail(DokumentId id, String titel, String status, Instant erfasstAm, String erfasstVon,
                             Set<PersonId> personen, List<OriginalDatei> originale,
                             String text, String pdfPfad, String vorschauPfad, List<String> warnungen,
                             Double konfidenz, String fehlergrund, String art, OrdnerId ordner, boolean kannWeg) {

    /** Ohne Einordnung (noch keiner Art und keinem Ordner zugeordnet). */
    public DokumentDetail(DokumentId id, String titel, String status, Instant erfasstAm, String erfasstVon,
                          Set<PersonId> personen, List<OriginalDatei> originale, String text, String pdfPfad,
                          String vorschauPfad, List<String> warnungen, Double konfidenz, String fehlergrund) {
        this(id, titel, status, erfasstAm, erfasstVon, personen, originale, text, pdfPfad, vorschauPfad, warnungen,
                konfidenz, fehlergrund, null, null, false);
    }

    /** Darf „Neu verarbeiten“ angeboten werden? */
    public boolean kannNeuVerarbeitetWerden() {
        return !"wartet".equals(status) && !"läuft".equals(status);
    }
}
