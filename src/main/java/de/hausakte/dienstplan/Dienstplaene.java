package de.hausakte.dienstplan;

import java.time.YearMonth;
import java.util.List;

/** Öffentliche Schnittstelle: geplante Dienste eines Monats (aus dem zuletzt ausgewerteten Plan dieses Monats). */
public interface Dienstplaene {
    List<GeplanterDienst> dienste(YearMonth monat);
}
