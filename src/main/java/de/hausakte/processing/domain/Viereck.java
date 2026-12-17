package de.hausakte.processing.domain;

import java.util.Comparator;
import java.util.List;

/** Die vier Blattecken auf einem Foto, im Uhrzeigersinn ab oben links. */
public record Viereck(Punkt obenLinks, Punkt obenRechts, Punkt untenRechts, Punkt untenLinks) {

    /** Mindestanteil der Bildfläche, damit es wirklich das Blatt ist und nicht z. B. ein Kästchen darauf. */
    static final double MIN_FLAECHENANTEIL = 0.25;

    public static Viereck aus(List<Punkt> punkte) {
        if (punkte.size() != 4) throw new IllegalArgumentException("Ein Viereck braucht genau 4 Punkte.");
        Punkt ol = punkte.stream().min(Comparator.comparingDouble(p -> p.x() + p.y())).orElseThrow();
        Punkt ur = punkte.stream().max(Comparator.comparingDouble(p -> p.x() + p.y())).orElseThrow();
        Punkt or = punkte.stream().max(Comparator.comparingDouble(p -> p.x() - p.y())).orElseThrow();
        Punkt ul = punkte.stream().min(Comparator.comparingDouble(p -> p.x() - p.y())).orElseThrow();
        return new Viereck(ol, or, ur, ul);
    }

    public List<Punkt> ecken() {
        return List.of(obenLinks, obenRechts, untenRechts, untenLinks);
    }

    public int zielBreite() {
        return (int) Math.round(Math.max(obenLinks.abstand(obenRechts), untenLinks.abstand(untenRechts)));
    }

    public int zielHoehe() {
        return (int) Math.round(Math.max(obenLinks.abstand(untenLinks), obenRechts.abstand(untenRechts)));
    }

    public boolean istPlausibel(int bildBreite, int bildHoehe) {
        return istKonvex() && flaeche() >= MIN_FLAECHENANTEIL * bildBreite * bildHoehe;
    }

    double flaeche() {
        var e = ecken();
        double summe = 0;
        for (int i = 0; i < 4; i++) {
            Punkt a = e.get(i), b = e.get((i + 1) % 4);
            summe += a.x() * b.y() - b.x() * a.y();
        }
        return Math.abs(summe) / 2;
    }

    private boolean istKonvex() {
        var e = ecken();
        int vorzeichen = 0;
        for (int i = 0; i < 4; i++) {
            Punkt a = e.get(i), b = e.get((i + 1) % 4), c = e.get((i + 2) % 4);
            double kreuz = (b.x() - a.x()) * (c.y() - b.y()) - (b.y() - a.y()) * (c.x() - b.x());
            int s = (int) Math.signum(kreuz);
            if (s == 0) continue;
            if (vorzeichen == 0) vorzeichen = s;
            else if (s != vorzeichen) return false;
        }
        return vorzeichen != 0;
    }
}
