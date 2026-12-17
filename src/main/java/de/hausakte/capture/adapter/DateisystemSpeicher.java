package de.hausakte.capture.adapter;

import de.hausakte.capture.application.DateiZuGross;
import de.hausakte.capture.application.OriginalSpeicher;
import de.hausakte.capture.application.Zwischenablage;
import de.hausakte.capture.domain.Speicherpfad;
import de.hausakte.shared.DeutschesFormat;
import de.hausakte.shared.Pruefsumme;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Speichert Originale unter {@code <daten>/originals/...}. Uploads landen zuerst in {@code <daten>/tmp} und werden
 * danach atomar verschoben – so gibt es nie halbe Dateien in der Ablage.
 */
public class DateisystemSpeicher implements OriginalSpeicher {

    private static final int KOPF_BYTES = 32;

    private final Path daten;
    private final Path tmp;

    public DateisystemSpeicher(Path daten) {
        this.daten = daten.toAbsolutePath().normalize();
        this.tmp = this.daten.resolve("tmp");
        try {
            Files.createDirectories(tmp);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Zwischenablage zwischenspeichern(InputStream inhalt, long maxBytes) {
        String referenz = UUID.randomUUID() + ".upload";
        Path datei = tmp.resolve(referenz);
        MessageDigest rechner = Pruefsumme.neuerRechner();
        byte[] kopf = new byte[KOPF_BYTES];
        long gesamt = 0;
        try (OutputStream aus = Files.newOutputStream(datei)) {
            byte[] puffer = new byte[64 * 1024];
            int n;
            while ((n = inhalt.read(puffer)) > 0) {
                if (gesamt < KOPF_BYTES) {
                    System.arraycopy(puffer, 0, kopf, (int) gesamt, (int) Math.min(n, KOPF_BYTES - gesamt));
                }
                gesamt += n;
                if (gesamt > maxBytes) {
                    throw new DateiZuGross("Die Datei ist zu groß (mehr als " + DeutschesFormat.groesse(maxBytes) + ").");
                }
                rechner.update(puffer, 0, n);
                aus.write(puffer, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            loescheStill(datei);
            if (e instanceof IOException io) throw new UncheckedIOException(io);
            throw (RuntimeException) e;
        }
        return new Zwischenablage(referenz, Pruefsumme.ausHex(HexFormat.of().formatHex(rechner.digest())), gesamt,
                Arrays.copyOf(kopf, (int) Math.min(gesamt, KOPF_BYTES)));
    }

    @Override
    public InputStream oeffnen(Zwischenablage zwischenablage) {
        try {
            return Files.newInputStream(tmp.resolve(zwischenablage.referenz()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void uebernehmen(Zwischenablage zwischenablage, Speicherpfad ziel) {
        Path zielDatei = sicher(ziel);
        try {
            Files.createDirectories(zielDatei.getParent());
            Files.move(tmp.resolve(zwischenablage.referenz()), zielDatei, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void verwerfen(Zwischenablage zwischenablage) {
        loescheStill(tmp.resolve(zwischenablage.referenz()));
    }

    @Override
    public void loeschen(Speicherpfad pfad) {
        loescheStill(sicher(pfad));
    }

    private Path sicher(Speicherpfad pfad) {
        Path aufgeloest = daten.resolve(pfad.relativ()).normalize();
        if (!aufgeloest.startsWith(daten) || aufgeloest.equals(daten)) {
            throw new IllegalArgumentException("Pfad außerhalb des Datenverzeichnisses: " + pfad.relativ());
        }
        return aufgeloest;
    }

    private static void loescheStill(Path datei) {
        try {
            Files.deleteIfExists(datei);
        } catch (IOException ignoriert) {
            // Aufräumen ist best effort
        }
    }
}
