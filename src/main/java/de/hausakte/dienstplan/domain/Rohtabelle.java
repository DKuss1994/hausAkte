package de.hausakte.dienstplan.domain;

import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @param datumszeilen alle Datumszeilen der Tabelle in Reihenfolge, auch leere Tage; {@code null} = unlesbares Datum
 */
public record Rohtabelle(List<Rohzeile> zeilen, List<MonthDay> datumszeilen) {

    public Rohtabelle {
        zeilen = List.copyOf(zeilen);
        datumszeilen = Collections.unmodifiableList(new ArrayList<>(datumszeilen));
    }

    /** Hängt die Tabelle einer weiteren Seite an. */
    public Rohtabelle plus(Rohtabelle weitere) {
        int versatz = datumszeilen.size();
        var alle = new ArrayList<>(zeilen);
        for (Rohzeile z : weitere.zeilen) {
            alle.add(new Rohzeile(z.index() + versatz, z.tagMonat(), z.wochentag(), z.art(), z.beginn(), z.ende(), z.stundenMin(),
                    z.auftrag(), z.dienst(), z.taetigkeit(), z.bemerkung(), z.unsicher(), z.zellen()));
        }
        var tage = new ArrayList<>(datumszeilen);
        tage.addAll(weitere.datumszeilen);
        return new Rohtabelle(alle, tage);
    }
}
