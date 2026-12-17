package de.hausakte.capture.domain;

import de.hausakte.shared.DeutschesFormat;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Liest ein ZIP Eintrag für Eintrag. Es wird nie ein Pfad aus dem ZIP benutzt – nur der reine Dateiname zur Anzeige
 * (kein „Zip Slip“). Ordner und Systemdateien (macOS) werden übersprungen.
 */
public class ZipEntpacker {

    @FunctionalInterface
    public interface EintragsVerarbeiter {
        void verarbeite(String dateiname, InputStream inhalt) throws IOException;
    }

    private final ZipGrenzen grenzen;

    public ZipEntpacker(ZipGrenzen grenzen) {
        this.grenzen = grenzen;
    }

    public void entpacke(InputStream zip, EintragsVerarbeiter verarbeiter) throws IOException {
        var zaehler = new Zaehler(grenzen.maxBytes());
        try (var eingabe = new ZipInputStream(zip)) {
            int dateien = 0;
            ZipEntry eintrag;
            while ((eintrag = eingabe.getNextEntry()) != null) {
                String name = dateiname(eintrag.getName());
                if (eintrag.isDirectory() || ueberspringen(eintrag.getName(), name)) {
                    continue;
                }
                if (++dateien > grenzen.maxDateien()) {
                    throw new ZipAbgelehnt("Das ZIP enthält mehr als " + grenzen.maxDateien() + " Dateien.");
                }
                verarbeiter.verarbeite(name, zaehler.fuer(eingabe));
            }
        }
    }

    static String dateiname(String pfad) {
        String normalisiert = pfad.replace('\\', '/');
        if (normalisiert.endsWith("/")) return "";
        return normalisiert.substring(normalisiert.lastIndexOf('/') + 1);
    }

    private static boolean ueberspringen(String pfad, String name) {
        return name.isEmpty() || name.startsWith(".") || pfad.replace('\\', '/').contains("__MACOSX/");
    }

    /** Zählt entpackte Bytes über alle Einträge und bricht bei Überschreitung ab. */
    private static final class Zaehler {
        private final long max;
        private long gelesen;

        Zaehler(long max) {
            this.max = max;
        }

        InputStream fuer(InputStream eintrag) {
            return new FilterInputStream(eintrag) {
                @Override
                public int read() throws IOException {
                    int b = super.read();
                    if (b >= 0) zaehle(1);
                    return b;
                }

                @Override
                public int read(byte[] puffer, int ab, int laenge) throws IOException {
                    int n = super.read(puffer, ab, laenge);
                    if (n > 0) zaehle(n);
                    return n;
                }

                @Override
                public void close() {
                    // Der ZipInputStream bleibt offen für den nächsten Eintrag.
                }
            };
        }

        private void zaehle(long n) {
            gelesen += n;
            if (gelesen > max) {
                throw new ZipAbgelehnt("Das ZIP ist entpackt zu groß (mehr als " + DeutschesFormat.groesse(max) + ").");
            }
        }
    }
}
