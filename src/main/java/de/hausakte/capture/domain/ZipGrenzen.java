package de.hausakte.capture.domain;

/** Schutz vor Zip-Bomben: höchstens so viele Dateien und so viele entpackte Bytes. */
public record ZipGrenzen(int maxDateien, long maxBytes) {
    public static final ZipGrenzen STANDARD = new ZipGrenzen(500, 2L * 1024 * 1024 * 1024);
}
