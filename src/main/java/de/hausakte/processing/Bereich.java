package de.hausakte.processing;

/** Rechteck in Pixeln auf einem Seitenbild. */
public record Bereich(int links, int oben, int breite, int hoehe) {

    public static Bereich um(Iterable<Wort> woerter) {
        int l = Integer.MAX_VALUE, o = Integer.MAX_VALUE, r = Integer.MIN_VALUE, u = Integer.MIN_VALUE;
        for (Wort w : woerter) {
            l = Math.min(l, w.links());
            o = Math.min(o, w.oben());
            r = Math.max(r, w.links() + w.breite());
            u = Math.max(u, w.oben() + w.hoehe());
        }
        if (l == Integer.MAX_VALUE) throw new IllegalArgumentException("Keine Wörter");
        return new Bereich(l, o, r - l, u - o);
    }

    public Bereich mitRand(int rand) {
        return new Bereich(Math.max(0, links - rand), Math.max(0, oben - rand), breite + 2 * rand, hoehe + 2 * rand);
    }
}
