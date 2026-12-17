package de.hausakte.dienstplan.domain;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

public record DienstplanZeile(LocalDate datum, Wochentag wochentag, ZeilenArt art, String dienst, LocalTime beginn,
                              LocalTime ende, Integer stundenMin, String auftrag, String taetigkeit, String bemerkung,
                              Set<Feld> unsicher, boolean korrigiert, Zellen zellen) {

    public DienstplanZeile {
        unsicher = unsicher.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(unsicher));
    }

    public boolean istDienst() {
        return art == ZeilenArt.DIENST;
    }

    public LocalDateTime beginnZeitpunkt() {
        return istDienst() && beginn != null && datum != null ? datum.atTime(beginn) : null;
    }

    /** Endet die Zeit vor (oder um) dem Beginn, liegt das Ende am Folgetag (Nachtschicht, Ende 00:00). */
    public LocalDateTime endeZeitpunkt() {
        if (!istDienst() || beginn == null || ende == null || datum == null) return null;
        return ende.isAfter(beginn) ? datum.atTime(ende) : datum.plusDays(1).atTime(ende);
    }

    public Integer anwesenheitMin() {
        LocalDateTime b = beginnZeitpunkt(), e = endeZeitpunkt();
        return b == null || e == null ? null : (int) Duration.between(b, e).toMinutes();
    }

    /** Pause = Anwesenheit − bezahlte Stunden (steht nicht im Plan, ergibt sich aus „Std.“). */
    public Integer pauseMin() {
        Integer anwesend = anwesenheitMin();
        return anwesend == null || stundenMin == null ? null : anwesend - stundenMin;
    }

    DienstplanZeile mitUnsicher(Set<Feld> felder) {
        return new DienstplanZeile(datum, wochentag, art, dienst, beginn, ende, stundenMin, auftrag, taetigkeit, bemerkung,
                felder, korrigiert, zellen);
    }
}
