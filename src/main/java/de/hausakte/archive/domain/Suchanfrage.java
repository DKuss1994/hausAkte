package de.hausakte.archive.domain;

import de.hausakte.archive.OrdnerId;
import de.hausakte.identity.PersonId;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.Set;

/**
 * Eine aufbereitete Suche: leere Eingaben sind keine Filter, ein vertauschter Zeitraum wird umgedreht,
 * Schnellfilter werden in normale Filter übersetzt. Zeitraum bezieht sich auf das Dokumentdatum.
 */
public record Suchanfrage(String text, PersonId person, OrdnerId ordner, String art, LocalDate von, LocalDate bis,
                          Set<Status> status, Sortierung sortierung) {

    public enum Sortierung { RELEVANZ, DATUM, HINZUGEFUEGT, TITEL }

    public static Suchanfrage aus(String q, String person, String ordner, String art, String von, String bis, String status,
                                  String schnell, LocalDate heute) {
        String text = leer(q) ? null : q.strip();
        LocalDate v = datum(von), b = datum(bis);
        Set<Status> s = EnumSet.noneOf(Status.class);
        if (!leer(status)) {
            try {
                s.add(Status.valueOf(status.strip()));
            } catch (IllegalArgumentException ignoriert) {
                // unbekannter Status: kein Filter
            }
        }
        Sortierung sort = text != null ? Sortierung.RELEVANZ : Sortierung.DATUM;
        switch (leer(schnell) ? "" : schnell.strip()) {
            case "diesen-monat" -> {
                v = YearMonth.from(heute).atDay(1);
                b = YearMonth.from(heute).atEndOfMonth();
            }
            case "unbestaetigt" -> s.addAll(EnumSet.of(Status.BITTE_BESTAETIGEN, Status.KLAERUNG_NOETIG));
            case "neu" -> sort = Sortierung.HINZUGEFUEGT;
            default -> { }
        }
        if (v != null && b != null && v.isAfter(b)) {
            LocalDate t = v;
            v = b;
            b = t;
        }
        return new Suchanfrage(text, person(person), ordner(ordner), leer(art) ? null : art.strip(), v, b, s, sort);
    }

    public Suchanfrage sortiertNach(Sortierung neu) {
        return new Suchanfrage(text, person, ordner, art, von, bis, status, neu);
    }

    public boolean hatFilter() {
        return person != null || ordner != null || art != null || von != null || bis != null || !status.isEmpty();
    }

    /**
     * Wandelt den Ausschnitt aus der Datenbank (Treffer zwischen \u0001 und \u0002) in sicheres HTML:
     * erst alles entschärfen, dann die Markierungen setzen.
     */
    public static String ausschnittAlsHtml(String roh) {
        if (roh == null) return "";
        String sicher = roh.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
        return sicher.replace("\u0001", "<mark>").replace("\u0002", "</mark>");
    }

    private static boolean leer(String s) {
        return s == null || s.isBlank();
    }

    private static LocalDate datum(String s) {
        if (leer(s)) return null;
        try {
            return LocalDate.parse(s.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static PersonId person(String s) {
        try {
            return leer(s) ? null : PersonId.aus(s.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static OrdnerId ordner(String s) {
        try {
            return leer(s) ? null : OrdnerId.aus(s.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
