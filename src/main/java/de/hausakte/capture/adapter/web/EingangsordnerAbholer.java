package de.hausakte.capture.adapter.web;

import de.hausakte.capture.application.Eingang;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.capture.application.ErfassungsErgebnis;
import de.hausakte.capture.domain.Eingangsordner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Holt Dateien aus dem Eingangsordner (daten/inbox, z. B. „Scan in Netzwerkordner“ vom Drucker) ab und verarbeitet sie
 * wie einen Upload. Abgeholte Dateien werden gelöscht; nicht unterstützte landen in inbox/abgelehnt.
 */
@Component
class EingangsordnerAbholer {

    private static final Logger LOG = LoggerFactory.getLogger(EingangsordnerAbholer.class);
    static final String BENUTZER = "scanner";

    private final ErfassungsDienst dienst;
    private final Path inbox;
    private final boolean aktiv;
    private final Eingangsordner eingangsordner = new Eingangsordner();

    EingangsordnerAbholer(ErfassungsDienst dienst, @Value("${hausakte.daten.verzeichnis}") Path daten,
                          @Value("${hausakte.inbox.aktiv:true}") boolean aktiv) {
        this.dienst = dienst;
        this.inbox = daten.resolve("inbox");
        this.aktiv = aktiv;
    }

    @Scheduled(fixedDelayString = "${hausakte.inbox.intervall:15s}", initialDelayString = "20s")
    void regelmaessig() {
        if (aktiv) einmal();
    }

    /** Ein Durchgang: fertige Dateien abholen. Liefert die Anzahl abgeholter Dateien. */
    synchronized int einmal() {
        int abgeholt = 0;
        try {
            Files.createDirectories(inbox);
            var dateien = new ArrayList<Eingangsordner.Datei>();
            try (Stream<Path> inhalt = Files.list(inbox)) {
                for (Path p : inhalt.filter(Files::isRegularFile).toList()) {
                    dateien.add(new Eingangsordner.Datei(p.getFileName().toString(), Files.size(p),
                            Files.getLastModifiedTime(p).toInstant()));
                }
            }
            for (Eingangsordner.Stapel stapel : eingangsordner.bereit(dateien, Instant.now())) {
                UUID stapelId = stapel.dateien().size() > 1 ? UUID.randomUUID() : null;
                int position = 0;
                for (Eingangsordner.Datei d : stapel.dateien()) {
                    abholen(inbox.resolve(d.name()), stapelId, position++);
                    eingangsordner.abgeholt(d.name());
                    abgeholt++;
                }
            }
        } catch (IOException e) {
            LOG.warn("Eingangsordner {} nicht lesbar: {}", inbox, e.getMessage());
        }
        return abgeholt;
    }

    private void abholen(Path datei, UUID stapel, int position) throws IOException {
        List<ErfassungsErgebnis> ergebnisse;
        try (InputStream inhalt = Files.newInputStream(datei)) {
            ergebnisse = dienst.erfasse(new Eingang(datei.getFileName().toString(), inhalt, Optional.empty(), false, BENUTZER,
                    stapel, position));
        }
        boolean abgelehnt = ergebnisse.stream().anyMatch(e -> e.art() == ErfassungsErgebnis.Art.ABGELEHNT);
        if (abgelehnt) {
            Path ziel = Files.createDirectories(inbox.resolve("abgelehnt")).resolve(datei.getFileName());
            Files.move(datei, ziel, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("Eingangsordner: {} abgelehnt ({})", datei.getFileName(), ergebnisse.getFirst().meldung());
        } else {
            Files.delete(datei); // gespeichert (oder schon vorhanden) – das Original liegt in der Ablage
            LOG.info("Eingangsordner: {} abgeholt", datei.getFileName());
        }
    }
}
