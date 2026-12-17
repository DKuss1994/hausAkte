package de.hausakte.shared;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/** SHA-256 eines Dateiinhalts, z. B. zur Dubletten-Erkennung. */
public record Pruefsumme(String hex) {

    private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");

    public Pruefsumme {
        hex = hex == null ? "" : hex.toLowerCase(Locale.ROOT);
        if (!HEX64.matcher(hex).matches()) {
            throw new IllegalArgumentException("Keine gültige SHA-256-Prüfsumme: " + hex);
        }
    }

    public static Pruefsumme ausHex(String hex) {
        return new Pruefsumme(hex);
    }

    public static Pruefsumme von(byte[] inhalt) {
        return new Pruefsumme(HexFormat.of().formatHex(neuerRechner().digest(inhalt)));
    }

    public static MessageDigest neuerRechner() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
