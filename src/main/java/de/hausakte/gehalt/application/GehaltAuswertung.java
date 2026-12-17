package de.hausakte.gehalt.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.gehalt.domain.AbrechnungsLeser;
import de.hausakte.gehalt.domain.Tarif;
import de.hausakte.jobs.JobBearbeiter;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Liest eine Gehaltsabrechnung aus dem OCR-Text und prüft sie rechnerisch. */
public class GehaltAuswertung implements JobBearbeiter {

    public static final String SCHRITT = "GEHALT";
    private static final Pattern ERKENNUNG = Pattern.compile("(?i)(gehalts|entgelt|verdienst|lohn)\\s*-?\\s*(und\\s+gehalts)?abrechnung");

    private final Function<DokumentId, Optional<DokumentDetail>> dokumente;
    private final GehaltRepository abrechnungen;
    private final Tarif tarif;

    public GehaltAuswertung(Function<DokumentId, Optional<DokumentDetail>> dokumente, GehaltRepository abrechnungen, Tarif tarif) {
        this.dokumente = dokumente;
        this.abrechnungen = abrechnungen;
        this.tarif = tarif;
    }

    public static boolean istAbrechnung(String text) {
        return text != null && ERKENNUNG.matcher(text).find();
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        DokumentId id = new DokumentId(dokumentId);
        String text = dokumente.apply(id).map(DokumentDetail::text)
                .orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
        var gelesen = AbrechnungsLeser.lies(text == null ? "" : text).geprueft(tarif);
        abrechnungen.speichern(id, abrechnungen.korrektur(id).map(k -> gelesen.korrigiert(k, tarif)).orElse(gelesen));
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // Dokument bleibt abgelegt; die Auswertung kann neu angestoßen werden.
    }
}
