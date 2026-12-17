package de.hausakte.processing.adapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class LokalerAusfuehrer implements Befehlsausfuehrer {

    @Override
    public Ergebnis ausfuehren(List<String> befehl, Duration zeitlimit) {
        try {
            Process prozess = new ProcessBuilder(befehl).start();
            prozess.getOutputStream().close();
            CompletableFuture<String> aus = lesen(prozess.getInputStream());
            CompletableFuture<String> fehler = lesen(prozess.getErrorStream());
            if (!prozess.waitFor(zeitlimit.toMillis(), TimeUnit.MILLISECONDS)) {
                prozess.destroyForcibly();
                throw new WerkzeugFehler(befehl.getFirst() + " hat das Zeitlimit von " + zeitlimit.toMinutes()
                        + " Minuten überschritten.");
            }
            return new Ergebnis(prozess.exitValue(), aus.join(), fehler.join());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WerkzeugFehler("Unterbrochen: " + befehl.getFirst());
        }
    }

    private static CompletableFuture<String> lesen(InputStream strom) {
        return CompletableFuture.supplyAsync(() -> {
            try (strom) {
                return new String(strom.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
