package de.hausakte.capture.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.DeutschesFormat;

import java.time.Instant;
import java.time.ZonedDateTime;

/** Ablageort relativ zum Datenverzeichnis, z. B. {@code originals/2026/12/<id>-1.jpg}. */
public record Speicherpfad(String relativ) {

    public static Speicherpfad fuerOriginal(DokumentId id, int nr, Dateiformat format, Instant zeitpunkt) {
        ZonedDateTime zeit = zeitpunkt.atZone(DeutschesFormat.ZEITZONE);
        return new Speicherpfad("originals/%04d/%02d/%s-%d.%s".formatted(
                zeit.getYear(), zeit.getMonthValue(), id.wert(), nr, format.endung()));
    }
}
