package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.jobs.JobBearbeiter;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Hintergrundschritt: lange Schreiben mit dem Sprachmodell zusammenfassen. */
public class ZusammenfassungErstellen implements JobBearbeiter {

    public static final String SCHRITT = "ZUSAMMENFASSUNG";
    /** Kürzere Texte liest man schneller selbst. */
    static final int MINDESTLAENGE = 800;

    private final Function<DokumentId, Optional<DokumentDetail>> dokumente;
    private final Zusammenfasser modell;
    private final BiConsumer<DokumentId, Zusammenfasser.Zusammenfassung> speichern;

    public ZusammenfassungErstellen(Function<DokumentId, Optional<DokumentDetail>> dokumente, Zusammenfasser modell,
                                    BiConsumer<DokumentId, Zusammenfasser.Zusammenfassung> speichern) {
        this.dokumente = dokumente;
        this.modell = modell;
        this.speichern = speichern;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        if (modell == null) return;
        DokumentId id = new DokumentId(dokumentId);
        var d = dokumente.apply(id).filter(x -> !x.kannWeg() && x.text() != null && x.text().strip().length() >= MINDESTLAENGE);
        if (d.isEmpty()) return;
        modell.zusammenfassen(d.get().text()).ifPresent(z -> speichern.accept(id, z));
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // ohne Zusammenfassung ist das Dokument trotzdem vollständig
    }
}
