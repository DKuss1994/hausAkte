package de.hausakte.shared;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Dateiformat, erkannt am Inhalt (Magic Bytes), nicht an der Dateiendung. */
public enum Dateiformat {
    JPG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    HEIC("heic", "image/heic"),
    PDF("pdf", "application/pdf"),
    ZIP("zip", "application/zip"),
    UNBEKANNT("bin", "application/octet-stream");

    private static final Set<String> HEIF_MARKEN = Set.of("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1");

    private final String endung;
    private final String medientyp;

    Dateiformat(String endung, String medientyp) {
        this.endung = endung;
        this.medientyp = medientyp;
    }

    public static Dateiformat erkenne(byte[] kopf) {
        if (beginntMit(kopf, 0xFF, 0xD8, 0xFF)) return JPG;
        if (beginntMit(kopf, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return PNG;
        if (beginntMit(kopf, '%', 'P', 'D', 'F', '-')) return PDF;
        if (beginntMit(kopf, 'P', 'K', 3, 4)) return ZIP;
        if (kopf.length >= 12 && "ftyp".equals(ascii(kopf, 4)) && HEIF_MARKEN.contains(ascii(kopf, 8))) return HEIC;
        return UNBEKANNT;
    }

    public String endung() {
        return endung;
    }

    public String medientyp() {
        return medientyp;
    }

    public boolean istUnterstuetzt() {
        return this != UNBEKANNT;
    }

    private static boolean beginntMit(byte[] daten, int... erwartet) {
        if (daten.length < erwartet.length) return false;
        for (int i = 0; i < erwartet.length; i++) {
            if ((daten[i] & 0xFF) != erwartet[i]) return false;
        }
        return true;
    }

    private static String ascii(byte[] daten, int ab) {
        return new String(daten, ab, 4, StandardCharsets.US_ASCII);
    }
}
