package de.hausakte;

import de.hausakte.processing.adapter.Befehlsausfuehrer;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * OCR-Werkzeuge für Tests: das echte Werkzeug-Image (deploy/werkzeuge, gebaut von ./bauen.sh) als Testcontainer.
 * Ein gemeinsames Verzeichnis wird unter gleichem Pfad eingebunden – so stimmen Pfade in Java und im Container überein.
 */
public final class Werkzeuge {

    public static final Path WURZEL;
    private static GenericContainer<?> container;

    static {
        try {
            WURZEL = Files.createTempDirectory("hausakte-test-").toRealPath();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Werkzeuge() {
    }

    private static synchronized GenericContainer<?> container() {
        if (container == null) {
            var unix = new com.sun.security.auth.module.UnixSystem();
            container = new GenericContainer<>(DockerImageName.parse("hausakte-werkzeuge:latest"))
                    .withCommand("sleep", "infinity")
                    .withFileSystemBind(WURZEL.toString(), WURZEL.toString(), BindMode.READ_WRITE)
                    .withCreateContainerCmdModifier(cmd -> cmd.withUser(unix.getUid() + ":" + unix.getGid()))
                    .withEnv("HOME", "/tmp");
            container.start();
        }
        return container;
    }

    /** Führt Befehle im Werkzeug-Container aus. */
    public static final Befehlsausfuehrer AUSFUEHRER = (List<String> befehl, Duration zeitlimit) -> {
        try {
            var e = container().execInContainer(befehl.toArray(String[]::new));
            return new Befehlsausfuehrer.Ergebnis(e.getExitCode(), e.getStdout(), e.getStderr());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    };

    public static Path ordner(String name) {
        try {
            return Files.createDirectories(WURZEL.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Zeichnet Textzeilen schwarz auf weiß – ein künstliches, aber echtes „Dokument“ für die OCR. */
    public static Path textbild(Path ziel, String... zeilen) {
        var bild = new BufferedImage(2480, 300 + zeilen.length * 110, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, bild.getWidth(), bild.getHeight());
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 64));
        for (int i = 0; i < zeilen.length; i++) {
            g.drawString(zeilen[i], 150, 200 + i * 110);
        }
        g.dispose();
        try {
            Files.createDirectories(ziel.getParent());
            javax.imageio.ImageIO.write(bild, "png", ziel.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ziel;
    }
}
