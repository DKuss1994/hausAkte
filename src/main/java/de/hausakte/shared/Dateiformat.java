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
    // Büro-Dateien: werden mit LibreOffice in ein PDF umgewandelt, der Text kommt direkt aus der Datei (keine OCR)
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    XLS("xls", "application/vnd.ms-excel"),
    ODS("ods", "application/vnd.oasis.opendocument.spreadsheet"),
    CSV("csv", "text/csv"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    DOC("doc", "application/msword"),
    ODT("odt", "application/vnd.oasis.opendocument.text"),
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

    /**
     * Wie {@link #erkenne(byte[])}, unterscheidet aber Büro-Dateien anhand der Endung: XLSX/DOCX/ODS/ODT sind technisch
     * ZIP-Archive, XLS/DOC OLE2-Container, CSV einfacher Text.
     */
    public static Dateiformat erkenne(byte[] kopf, String dateiname) {
        Dateiformat f = erkenne(kopf);
        String n = dateiname == null ? "" : dateiname.toLowerCase(java.util.Locale.ROOT).strip();
        String endung = n.contains(".") ? n.substring(n.lastIndexOf('.') + 1) : "";
        if (f == ZIP) {
            return switch (endung) {
                case "xlsx", "xlsm" -> XLSX;
                case "docx" -> DOCX;
                case "ods" -> ODS;
                case "odt" -> ODT;
                default -> ZIP;
            };
        }
        if (f == UNBEKANNT && beginntMit(kopf, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)) {
            return switch (endung) {
                case "xls" -> XLS;
                case "doc" -> DOC;
                default -> UNBEKANNT;
            };
        }
        if (f == UNBEKANNT && endung.equals("csv") && istText(kopf)) return CSV;
        return f;
    }

    /** Wird mit LibreOffice in PDF umgewandelt. */
    public boolean istBuero() {
        return switch (this) {
            case XLSX, XLS, ODS, CSV, DOCX, DOC, ODT -> true;
            default -> false;
        };
    }

    private static boolean istText(byte[] kopf) {
        for (byte b : kopf) if (b == 0) return false;
        return kopf.length > 0;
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
