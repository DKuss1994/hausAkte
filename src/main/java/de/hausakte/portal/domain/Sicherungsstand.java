package de.hausakte.portal.domain;

import de.hausakte.shared.DeutschesFormat;

import java.time.Duration;
import java.time.Instant;

/** Bewertet den letzten Sicherungslauf für die Anzeige auf der Startseite. */
public record Sicherungsstand(Stufe stufe, String text, String hinweis) {

    public enum Stufe { GUT, HINWEIS, WARNUNG }

    static final Duration HOECHSTENS = Duration.ofDays(2);
    /** Darunter wird es auf der Sicherungsplatte eng (restic braucht Platz für neue Stände). */
    static final long KNAPP_GB = 20;

    public static Sicherungsstand bewerte(Sicherungsstatus status, Instant jetzt) {
        if (status == null || status.zeit() == null) {
            return new Sicherungsstand(Stufe.WARNUNG, "Noch keine Sicherung",
                    "Bitte ./sichern.sh ausführen und mit ./sichern.sh --zeitplan die nächtliche Sicherung einrichten.");
        }
        String text = "Letzte Sicherung: " + DeutschesFormat.datumZeit(status.zeit())
                + (status.ziel() == null || status.ziel().isBlank() ? "" : " nach " + status.ziel())
                + (status.freiGb() == null ? "" : " · noch " + status.freiGb() + " GB frei");
        if (!status.erfolg()) {
            return new Sicherungsstand(Stufe.WARNUNG, "Sicherung fehlgeschlagen am " + DeutschesFormat.datumZeit(status.zeit()),
                    status.meldung());
        }
        long tage = Duration.between(status.zeit(), jetzt).toDays();
        if (Duration.between(status.zeit(), jetzt).compareTo(HOECHSTENS) > 0) {
            return new Sicherungsstand(Stufe.WARNUNG, text, "Die letzte Sicherung ist vor " + tage + " Tagen gelaufen – läuft der Rechner nachts?");
        }
        if (status.freiGb() != null && status.freiGb() < KNAPP_GB) {
            return new Sicherungsstand(Stufe.WARNUNG, text, "Auf der Sicherungsplatte sind nur noch " + status.freiGb()
                    + " GB frei – bald passt keine neue Sicherung mehr drauf.");
        }
        if (status.lokal()) {
            return new Sicherungsstand(Stufe.HINWEIS, text, "Die Sicherung liegt auf derselben Platte wie die Daten. "
                    + "Gegen einen Plattendefekt hilft sie nicht – später eine externe Platte oder ein NAS einrichten.");
        }
        return new Sicherungsstand(Stufe.GUT, text, null);
    }
}
