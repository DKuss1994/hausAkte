package de.hausakte.archive.domain;

import java.time.LocalDate;

/** Richtwert-Aufbewahrung: endet am 31.12. des n-ten Jahres nach dem Dokumentjahr. */
public final class Aufbewahrung {

    public enum Stand { DARF_WEG, BALD, AUFBEWAHREN, DAUERHAFT }

    private Aufbewahrung() {
    }

    public static LocalDate bis(LocalDate datum, Integer jahre) {
        return jahre == null ? null : LocalDate.of(datum.getYear() + jahre, 12, 31);
    }

    public static Stand stand(LocalDate datum, Integer jahre, LocalDate heute) {
        LocalDate bis = bis(datum, jahre);
        if (bis == null) return Stand.DAUERHAFT;
        if (bis.isBefore(heute)) return Stand.DARF_WEG;
        return bis.getYear() <= heute.getYear() + 1 ? Stand.BALD : Stand.AUFBEWAHREN;
    }
}
