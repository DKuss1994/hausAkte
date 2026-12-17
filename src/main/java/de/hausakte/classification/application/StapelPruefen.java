package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Stapelablage;
import de.hausakte.classification.domain.ArtErgebnis;
import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.classification.domain.Seitenfolge;
import de.hausakte.classification.domain.Vorschlag;
import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Prüft einen Stapel: Welche benachbarten Fotos gehören zusammen? Diese werden zu einem Dokument mit mehreren Seiten,
 * alle anderen werden einzeln erkannt. Bei Unsicherheit wird gefragt; das zweite Foto wartet dann auf die Antwort.
 */
public class StapelPruefen implements JobBearbeiter {

    public static final String SCHRITT = "STAPEL";
    public static final String ZUSAMMEN = "__zusammen:";
    public static final String GETRENNT = "__getrennt";

    private final Stapelablage stapelablage;
    private final ErkennungsPorts.Dokumente dokumente;
    private final ErkennungsPorts.Arten arten;
    private final Warteschlange warteschlange;
    private final KlaerungRepository klaerungen;

    public StapelPruefen(Stapelablage stapelablage, ErkennungsPorts.Dokumente dokumente, ErkennungsPorts.Arten arten,
                         Warteschlange warteschlange, KlaerungRepository klaerungen) {
        this.stapelablage = stapelablage;
        this.dokumente = dokumente;
        this.arten = arten;
        this.warteschlange = warteschlange;
        this.klaerungen = klaerungen;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID stapel) {
        List<DokumentId> fotos = stapelablage.imStapel(stapel);
        stapelablage.stapelAbschliessen(stapel);

        var gruppen = new ArrayList<List<DokumentId>>();
        Set<DokumentId> wartetAufAntwort = new HashSet<>();
        String vorherText = null, vorherArt = null;
        for (DokumentId foto : fotos) {
            String text = dokumente.finde(foto).map(DokumentDetail::text).orElse("");
            String art = sichereArt(text);
            if (gruppen.isEmpty()) {
                gruppen.add(new ArrayList<>(List.of(foto)));
            } else {
                var urteil = Seitenfolge.pruefe(vorherText, text, vorherArt, art);
                switch (urteil.stufe()) {
                    case ZUSAMMEN -> gruppen.getLast().add(foto);
                    case GETRENNT -> gruppen.add(new ArrayList<>(List.of(foto)));
                    case UNSICHER -> {
                        gruppen.add(new ArrayList<>(List.of(foto)));
                        wartetAufAntwort.add(foto);
                        DokumentId davor = fotos.get(fotos.indexOf(foto) - 1);
                        klaerungen.speichern(new Klaerung(UUID.randomUUID(), foto, "Gehört dieses Foto zum Foto davor?",
                                List.of(new Vorschlag(ZUSAMMEN + davor, null, "Ja, zusammenführen"),
                                        new Vorschlag(GETRENNT, null, "Nein, eigenes Dokument")),
                                urteil.gruende(), null, Instant.now()));
                    }
                }
            }
            vorherText = text;
            vorherArt = art;
        }

        for (List<DokumentId> gruppe : gruppen) {
            if (gruppe.size() > 1) {
                stapelablage.zusammenfuehren(gruppe); // wird neu gelesen und danach erkannt
            } else if (!wartetAufAntwort.contains(gruppe.getFirst())) {
                warteschlange.einreihen(DokumentErkennen.SCHRITT, gruppe.getFirst().wert(), Prioritaet.NEU);
            }
        }
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID stapel, String grund) {
        // Fotos bleiben einzeln; sie können von Hand eingeordnet werden.
    }

    private String sichereArt(String text) {
        ArtErgebnis e = ArtErkennung.bewerte(text, arten.alle());
        return e.konfidenz().wert() >= Konfidenz.BESTAETIGEN ? e.beste().art() : null;
    }
}
