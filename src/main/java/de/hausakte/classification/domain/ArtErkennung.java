package de.hausakte.classification.domain;

import de.hausakte.profile.Dokumentart;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Stufe 1 der Erkennung: Stichwörter und Ausschlusswörter aus den Dokumentarten. */
public final class ArtErkennung {

    static final String SONSTIGES = "sonstiges";

    private ArtErkennung() {
    }

    public static ArtErgebnis bewerte(String text, List<Dokumentart> arten) {
        String t = Textsuche.normal(text);
        var kandidaten = new ArrayList<ArtKandidat>();
        for (Dokumentart art : arten) {
            double punkte = 0;
            var gruende = new ArrayList<String>();
            for (String wort : art.schluesselwoerter()) {
                if (Textsuche.enthaelt(t, wort)) {
                    punkte += wort.length() >= 15 ? 2 : 1;
                    gruende.add("Stichwort „" + wort + "“");
                }
            }
            for (String wort : art.ausschluss()) {
                if (Textsuche.enthaelt(t, wort)) {
                    punkte -= 2;
                    gruende.add("spricht dagegen: „" + wort + "“");
                }
            }
            kandidaten.add(new ArtKandidat(art.schluessel(), punkte, gruende));
        }
        kandidaten.sort(Comparator.comparingDouble(ArtKandidat::punkte).reversed());
        if (kandidaten.isEmpty() || kandidaten.getFirst().punkte() <= 0) {
            kandidaten.sort(Comparator.comparing(k -> !k.art().equals(SONSTIGES)));
            return new ArtErgebnis(kandidaten, Konfidenz.KEINE);
        }
        double zweite = kandidaten.size() > 1 ? kandidaten.get(1).punkte() : 0;
        return new ArtErgebnis(kandidaten, Konfidenz.ausPunkten(kandidaten.getFirst().punkte(), zweite));
    }

    /** Zusatzpunkte aus einer weiteren Stufe (z. B. Ähnlichkeit zu bestätigten Dokumenten); Konfidenz wird neu berechnet. */
    public static ArtErgebnis plus(ArtErgebnis ergebnis, String art, double punkte, String grund) {
        var neu = new ArrayList<ArtKandidat>();
        boolean gefunden = false;
        for (ArtKandidat k : ergebnis.kandidaten()) {
            if (k.art().equals(art)) {
                var g = new ArrayList<>(k.gruende());
                g.add(grund);
                neu.add(new ArtKandidat(k.art(), k.punkte() + punkte, g));
                gefunden = true;
            } else {
                neu.add(k);
            }
        }
        if (!gefunden) return ergebnis;
        neu.sort(Comparator.comparingDouble(ArtKandidat::punkte).reversed());
        double zweite = neu.size() > 1 ? neu.get(1).punkte() : 0;
        return new ArtErgebnis(neu, Konfidenz.ausPunkten(neu.getFirst().punkte(), zweite));
    }
}
