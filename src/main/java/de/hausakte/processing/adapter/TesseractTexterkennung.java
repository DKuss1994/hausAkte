package de.hausakte.processing.adapter;

import de.hausakte.processing.application.Texterkennung;
import de.hausakte.processing.domain.Ausrichtung;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** Tesseract 5 mit dem genauen deutschen Modell (tessdata_best). */
public class TesseractTexterkennung implements Texterkennung {

    private static final Duration ZEITLIMIT = Duration.ofMinutes(10);
    private final Befehlsausfuehrer ausfuehrer;

    public TesseractTexterkennung(Befehlsausfuehrer ausfuehrer) {
        this.ausfuehrer = ausfuehrer;
    }

    @Override
    public Ausrichtung ausrichtung(Path bild) {
        var ergebnis = ausfuehrer.ausfuehren(
                List.of("tesseract", bild.toString(), "stdout", "--psm", "0", "--dpi", "300"), ZEITLIMIT);
        // Bei sehr wenig Text kann Tesseract die Ausrichtung nicht bestimmen – dann bleibt das Bild, wie es ist.
        return ergebnis.exitCode() == 0 ? Ausrichtung.ausOsd(ergebnis.ausgabe()) : new Ausrichtung(0, 0);
    }

    @Override
    public String tsv(Path bild, int psm) {
        List<String> befehl = List.of("tesseract", bild.toString(), "stdout", "-l", "deu", "--psm", String.valueOf(psm),
                "--dpi", "300", "tsv");
        return ausfuehrer.ausfuehren(befehl, ZEITLIMIT).erfolgreichOderFehler(befehl).ausgabe();
    }
}
