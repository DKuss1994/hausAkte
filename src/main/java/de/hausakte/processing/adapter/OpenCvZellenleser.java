package de.hausakte.processing.adapter;

import de.hausakte.processing.Bereich;
import de.hausakte.processing.Zellenleser;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Rect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Liest eine einzelne Zelle mehrfach: Ausschnitt vergrößern, zwei Bildvarianten, drei Tesseract-Modi für eine
 * Textzeile bzw. ein Wort, nur erlaubte Zeichen. Ergibt sechs unabhängige Lesungen für eine Mehrheitsentscheidung.
 */
public class OpenCvZellenleser implements Zellenleser {

    static {
        nu.pattern.OpenCV.loadLocally();
    }

    private static final List<String> MODI = List.of("7", "8", "13");
    private final Path daten;
    private final Befehlsausfuehrer ausfuehrer;

    public OpenCvZellenleser(Path daten, Befehlsausfuehrer ausfuehrer) {
        this.daten = daten;
        this.ausfuehrer = ausfuehrer;
    }

    @Override
    public List<String> lesen(String seitenbildPfad, Bereich bereich, String erlaubteZeichen) {
        Mat seite = Imgcodecs.imread(daten.resolve(seitenbildPfad).toString(), Imgcodecs.IMREAD_GRAYSCALE);
        if (seite.empty()) throw new WerkzeugFehler("Seitenbild nicht lesbar: " + seitenbildPfad);
        int x = Math.max(0, bereich.links()), y = Math.max(0, bereich.oben());
        int b = Math.min(bereich.breite(), seite.cols() - x), h = Math.min(bereich.hoehe(), seite.rows() - y);
        if (b <= 0 || h <= 0) return List.of();

        Mat ausschnitt = new Mat();
        Imgproc.resize(seite.submat(new Rect(x, y, b, h)), ausschnitt, new Size(b * 3, h * 3), 0, 0, Imgproc.INTER_CUBIC);
        Core.copyMakeBorder(ausschnitt, ausschnitt, 30, 30, 30, 30, Core.BORDER_CONSTANT, new Scalar(255));
        Mat sw = new Mat();
        Imgproc.threshold(ausschnitt, sw, 0, 255, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU);

        Path ordner = arbeitsordner();
        try {
            Path grau = ordner.resolve("grau.png"), schwarzweiss = ordner.resolve("sw.png");
            Imgcodecs.imwrite(grau.toString(), ausschnitt);
            Imgcodecs.imwrite(schwarzweiss.toString(), sw);
            var lesungen = new ArrayList<String>();
            for (Path bild : List.of(grau, schwarzweiss)) {
                for (String psm : MODI) {
                    var ergebnis = ausfuehrer.ausfuehren(List.of("tesseract", bild.toString(), "stdout", "-l", "deu", "--psm", psm,
                            "--dpi", "300", "-c", "tessedit_char_whitelist=" + erlaubteZeichen), Duration.ofMinutes(2));
                    if (ergebnis.exitCode() == 0) lesungen.add(ergebnis.ausgabe().strip());
                }
            }
            return lesungen;
        } finally {
            loeschen(ordner);
        }
    }

    private Path arbeitsordner() {
        try {
            return Files.createTempDirectory(Files.createDirectories(daten.resolve("arbeit")), "zelle-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void loeschen(Path ordner) {
        try (Stream<Path> inhalt = Files.walk(ordner)) {
            inhalt.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignoriert) {
            // best effort
        }
    }
}
