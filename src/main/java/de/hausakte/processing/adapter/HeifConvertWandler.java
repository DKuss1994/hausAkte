package de.hausakte.processing.adapter;

import de.hausakte.processing.application.HeicWandler;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** HEIC (iPhone) → JPG mit libheif. */
public class HeifConvertWandler implements HeicWandler {

    private final Befehlsausfuehrer ausfuehrer;

    public HeifConvertWandler(Befehlsausfuehrer ausfuehrer) {
        this.ausfuehrer = ausfuehrer;
    }

    @Override
    public void zuJpg(Path heic, Path ziel) {
        var befehl = List.of("heif-convert", "-q", "95", heic.toString(), ziel.toString());
        ausfuehrer.ausfuehren(befehl, Duration.ofMinutes(5)).erfolgreichOderFehler(befehl);
    }
}
