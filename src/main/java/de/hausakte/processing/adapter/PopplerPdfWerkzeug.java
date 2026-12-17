package de.hausakte.processing.adapter;

import de.hausakte.processing.application.PdfWerkzeug;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/** PDF-Werkzeuge: poppler (pdftotext, pdftoppm), img2pdf und OCRmyPDF. */
public class PopplerPdfWerkzeug implements PdfWerkzeug {

    private static final Duration ZEITLIMIT = Duration.ofMinutes(30);
    private final Befehlsausfuehrer ausfuehrer;

    public PopplerPdfWerkzeug(Befehlsausfuehrer ausfuehrer) {
        this.ausfuehrer = ausfuehrer;
    }

    @Override
    public List<String> textJeSeite(Path pdf) {
        var befehl = List.of("pdftotext", "-layout", "-enc", "UTF-8", pdf.toString(), "-");
        String text = ausfuehrer.ausfuehren(befehl, ZEITLIMIT).erfolgreichOderFehler(befehl).ausgabe();
        var seiten = new ArrayList<>(Arrays.asList(text.split("\f", -1)));
        if (!seiten.isEmpty() && seiten.getLast().isBlank()) seiten.removeLast(); // nach der letzten Seite steht ein \f
        return seiten;
    }

    @Override
    public List<Path> rasterisieren(Path pdf, Path ordner) {
        var befehl = List.of("pdftoppm", "-r", "300", "-png", pdf.toString(), ordner.resolve("seite").toString());
        ausfuehrer.ausfuehren(befehl, ZEITLIMIT).erfolgreichOderFehler(befehl);
        try (Stream<Path> dateien = Files.list(ordner)) {
            // pdftoppm nummeriert seite-1.png … bzw. seite-01.png …; numerisch sortieren
            return dateien.filter(p -> p.getFileName().toString().matches("seite-\\d+\\.png"))
                    .sorted((a, b) -> Integer.compare(nummer(a), nummer(b)))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void durchsuchbar(List<Path> bilder, Path ziel) {
        Path roh = ziel.resolveSibling(ziel.getFileName() + ".roh.pdf");
        try {
            var bildZuPdf = new ArrayList<>(List.of("img2pdf", "--pagesize", "A4", "--fit", "into", "--output", roh.toString()));
            bilder.forEach(b -> bildZuPdf.add(b.toString()));
            ausfuehrer.ausfuehren(bildZuPdf, ZEITLIMIT).erfolgreichOderFehler(bildZuPdf);
            var ocr = List.of("ocrmypdf", "-l", "deu", "--jobs", "1", "--output-type", "pdf", "--optimize", "1",
                    "--quiet", roh.toString(), ziel.toString());
            ausfuehrer.ausfuehren(ocr, ZEITLIMIT).erfolgreichOderFehler(ocr);
        } finally {
            try {
                Files.deleteIfExists(roh);
            } catch (IOException ignoriert) {
                // best effort
            }
        }
    }

    private static int nummer(Path p) {
        return Integer.parseInt(p.getFileName().toString().replaceAll("\\D", ""));
    }
}
