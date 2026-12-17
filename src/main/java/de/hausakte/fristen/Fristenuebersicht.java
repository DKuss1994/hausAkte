package de.hausakte.fristen;

import java.time.LocalDate;
import java.util.List;

/** Öffentliche Schnittstelle: die nächsten offenen Fristen (für die Startseite). */
public interface Fristenuebersicht {

    record Naechste(String dokumentId, String titel, LocalDate datum, String art, boolean ueberfaellig, boolean bald) {
    }

    List<Naechste> naechste(int anzahl);
}
