package de.hausakte.dubletten.application;

import java.util.List;
import java.util.UUID;

public interface DublettenRepository {

    record Kandidat(UUID id, String text) {
    }

    record Paar(UUID id, UUID neuer, String neuerTitel, UUID aelter, String aelterTitel, double aehnlichkeit) {
    }

    String text(UUID dokument);

    /** Dokumente mit Text ähnlicher Länge (ohne das Dokument selbst). */
    List<Kandidat> kandidaten(UUID dokument, int laenge);

    /** Speichert das Paar, wenn es noch nicht bekannt ist (auch nicht als „keine Dublette“). */
    void merken(UUID dokument, UUID gleicht, double aehnlichkeit);

    void keineDublette(UUID paar);

    List<Paar> offene();

    List<Paar> offeneFuer(UUID dokument);
}
