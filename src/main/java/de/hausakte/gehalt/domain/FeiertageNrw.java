package de.hausakte.gehalt.domain;

import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/** Gesetzliche Feiertage in Nordrhein-Westfalen (lokal berechnet) plus Oster- und Pfingstsonntag (zählen laut MTV NRW). */
public final class FeiertageNrw {

    private FeiertageNrw() {
    }

    public static Map<LocalDate, String> imJahr(int jahr) {
        LocalDate ostern = ostersonntag(jahr);
        var f = new TreeMap<LocalDate, String>();
        f.put(LocalDate.of(jahr, 1, 1), "Neujahr");
        f.put(ostern.minusDays(2), "Karfreitag");
        f.put(ostern, "Ostersonntag");
        f.put(ostern.plusDays(1), "Ostermontag");
        f.put(LocalDate.of(jahr, 5, 1), "Tag der Arbeit");
        f.put(ostern.plusDays(39), "Christi Himmelfahrt");
        f.put(ostern.plusDays(49), "Pfingstsonntag");
        f.put(ostern.plusDays(50), "Pfingstmontag");
        f.put(ostern.plusDays(60), "Fronleichnam");
        f.put(LocalDate.of(jahr, 10, 3), "Tag der Deutschen Einheit");
        f.put(LocalDate.of(jahr, 11, 1), "Allerheiligen");
        f.put(LocalDate.of(jahr, 12, 25), "1. Weihnachtstag");
        f.put(LocalDate.of(jahr, 12, 26), "2. Weihnachtstag");
        return f;
    }

    /** Gaußsche Osterformel (gregorianischer Kalender). */
    static LocalDate ostersonntag(int j) {
        int a = j % 19, b = j / 100, c = j % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451, monat = (h + l - 7 * m + 114) / 31, tag = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(j, monat, tag);
    }
}
