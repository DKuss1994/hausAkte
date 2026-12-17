package de.hausakte.dienstplan.domain;

import java.time.LocalTime;
import java.time.MonthDay;
import java.util.Set;

/**
 * Eine gelesene Tabellenzeile vor der Auswertung (noch ohne Jahr).
 *
 * @param index Position unter allen Datumszeilen der Tabelle (auch leere Tage) – für das Ergänzen unlesbarer Daten
 */
public record Rohzeile(int index, MonthDay tagMonat, Wochentag wochentag, ZeilenArt art, LocalTime beginn, LocalTime ende,
                       Integer stundenMin, String auftrag, String dienst, String taetigkeit, String bemerkung,
                       Set<Feld> unsicher, Zellen zellen) {

    public Rohzeile {
        unsicher = Set.copyOf(unsicher);
    }
}
