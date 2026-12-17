package de.hausakte.fristen.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.fristen.domain.Fristerkennung;
import de.hausakte.jobs.JobBearbeiter;

import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** Hintergrundschritt nach der OCR: Fristen im Text finden. */
public class FristenErkennen implements JobBearbeiter {

    public static final String SCHRITT = "FRISTEN";
    private final Function<DokumentId, Optional<DokumentDetail>> dokumente;
    private final FristRepository fristen;

    public FristenErkennen(Function<DokumentId, Optional<DokumentDetail>> dokumente, FristRepository fristen) {
        this.dokumente = dokumente;
        this.fristen = fristen;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        DokumentId id = new DokumentId(dokumentId);
        dokumente.apply(id).ifPresent(d -> fristen.erkannteErsetzen(id,
                Fristerkennung.finde(d.text(), d.erfasstAm().atZone(ZoneId.of("Europe/Berlin")).toLocalDate())));
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // nichts zu tun
    }
}
