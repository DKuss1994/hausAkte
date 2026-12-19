package de.hausakte.shared;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Deutsche Anzeigeformate (Datum, Größen). */
public final class DeutschesFormat {

    public static final ZoneId ZEITZONE = ZoneId.of("Europe/Berlin");
    private static final DateTimeFormatter DATUM_ZEIT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZEITZONE);

    private DeutschesFormat() {
    }

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZEITZONE);

    public static String datum(Instant zeitpunkt) {
        return DATUM.format(zeitpunkt);
    }

    public static String datumZeit(Instant zeitpunkt) {
        return DATUM_ZEIT.format(zeitpunkt);
    }

    public static String groesse(long bytes) {
        if (bytes < 1024) return bytes + " Bytes";
        if (bytes < 1024 * 1024) return String.format(Locale.GERMANY, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.GERMANY, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
