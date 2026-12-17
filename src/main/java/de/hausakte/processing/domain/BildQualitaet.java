package de.hausakte.processing.domain;

import java.util.ArrayList;
import java.util.List;

/** Bewertet ein Foto. Schwellwerte kalibriert an echten Handyfotos (siehe BildbearbeitungGoldenIT). */
public final class BildQualitaet {

    static final double MIN_SCHAERFE = 60;
    static final double MIN_HELLIGKEIT = 85;
    static final double MAX_HELLIGKEIT = 240;
    static final double MIN_KONTRAST = 20;

    private BildQualitaet() {
    }

    public static List<Warnung> bewerte(Messwerte m) {
        var warnungen = new ArrayList<Warnung>();
        if (m.schaerfe() < MIN_SCHAERFE) warnungen.add(Warnung.UNSCHARF);
        if (m.helligkeit() < MIN_HELLIGKEIT) warnungen.add(Warnung.ZU_DUNKEL);
        if (m.helligkeit() > MAX_HELLIGKEIT) warnungen.add(Warnung.UEBERBELICHTET);
        if (m.kontrast() < MIN_KONTRAST) warnungen.add(Warnung.WENIG_KONTRAST);
        return warnungen;
    }
}
