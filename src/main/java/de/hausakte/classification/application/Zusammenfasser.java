package de.hausakte.classification.application;

import java.util.List;
import java.util.Optional;

/** Port: lokales Sprachmodell fasst einen langen Text zusammen. */
@FunctionalInterface
public interface Zusammenfasser {

    /** @param kurz 1–3 Sätze; @param punkte das Wichtigste (was ist zu tun, Beträge, Fristen) */
    record Zusammenfassung(String kurz, List<String> punkte) {
        public Zusammenfassung {
            punkte = punkte == null ? List.of() : List.copyOf(punkte);
        }
    }

    /** @throws Sprachmodell.NichtErreichbar wenn Ollama nicht läuft (der Job wird später wiederholt) */
    Optional<Zusammenfassung> zusammenfassen(String text);
}
