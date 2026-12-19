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
    public void ausBuero(Path original, Path ziel) {
        try {
            Files.createDirectories(ziel.getParent());
            // neben dem Ziel arbeiten (Arbeitsordner des Dokuments); eigenes Profil: parallele Aufrufe stören sich nicht
            Path ordner = Files.createTempDirectory(ziel.getParent(), "buero");
            Path profil = Files.createTempDirectory(ziel.getParent(), "lo-profil");
            try {
                var befehl = new ArrayList<>(List.of("soffice", "--headless", "--norestore", "-env:UserInstallation=" + profil.toUri()));
                if (original.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".csv")) {
                    befehl.add("--infilter=" + csvFilter(original));
                }
                befehl.addAll(List.of("--convert-to", "pdf", "--outdir", ordner.toString(), original.toString()));
                ausfuehrer.ausfuehren(befehl, Duration.ofMinutes(5)).erfolgreichOderFehler(befehl);
                String name = original.getFileName().toString();
                Path pdf = ordner.resolve((name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name) + ".pdf");
                if (!Files.exists(pdf)) throw new WerkzeugFehler("LibreOffice hat kein PDF erzeugt: " + name);
                Files.createDirectories(ziel.getParent());
                Files.move(pdf, ziel, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                loeschen(ordner);
                loeschen(profil);
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * CSV-Importfilter: Trennzeichen aus der ersten Zeile (deutsche Dateien meist „;“), UTF-8, und alle Spalten als Text –
     * damit „1.250,00“ genau so im PDF steht und nicht als englische Zahl umgedeutet wird.
     */
    static String csvFilter(Path csv) throws java.io.IOException {
        String erste;
        try (var leser = Files.newBufferedReader(csv, java.nio.charset.StandardCharsets.UTF_8)) {
            erste = java.util.Objects.requireNonNullElse(leser.readLine(), "");
        } catch (java.nio.charset.MalformedInputException e) {
            erste = "";
        }
        long semikolon = erste.chars().filter(c -> c == ';').count(), komma = erste.chars().filter(c -> c == ',').count(),
                tab = erste.chars().filter(c -> c == '\t').count();
        int trenner = tab > semikolon && tab > komma ? 9 : komma > semikolon ? 44 : 59;
        var spalten = new java.util.StringJoiner("/");
        for (int i = 1; i <= 100; i++) spalten.add(i + "/2");
        return "CSV:" + trenner + ",34,76,1," + spalten;
    }

    private static void loeschen(Path ordner) throws java.io.IOException {
        if (!Files.exists(ordner)) return;
        try (Stream<Path> alle = Files.walk(ordner)) {
            for (Path p : alle.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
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
