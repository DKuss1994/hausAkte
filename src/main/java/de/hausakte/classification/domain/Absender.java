package de.hausakte.classification.domain;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Feste Kennzeichen eines Absenders: Domain (aus Mail- oder Webadresse), IBAN, Steuernummer, Telefonnummer.
 * Ob ein Kennzeichen wirklich einen Absender meint (und nicht z. B. die eigene IBAN), entscheidet erst das Gelernte.
 */
public final class Absender {

    private static final Pattern DOMAIN = Pattern.compile("(?i)(?:@|www\\.)([a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,6})(?![a-z0-9-])");
    private static final Pattern IBAN = Pattern.compile("(?i)(?<![a-z0-9])(DE\\s?\\d{2}(?:\\s?\\d{4}){4}\\s?\\d{2})(?!\\d)");
    private static final Pattern STEUERNUMMER = Pattern.compile("(?<![\\d/])(\\d{2,3}/\\d{3,4}/\\d{4,5})(?![\\d/])");
    private static final Pattern TELEFON = Pattern.compile("(?i)(?<![a-z])(?:tel(?:efon)?|fon)\\.?(?:-?nr\\.?)?\\s*:?\\s*((?:\\+49|0)[\\d /()-]{5,20}\\d)");
    private static final Set<String> FREEMAIL = Set.of("web.de", "gmx.de", "gmx.net", "gmail.com", "googlemail.com", "t-online.de",
            "outlook.com", "outlook.de", "hotmail.com", "hotmail.de", "yahoo.com", "yahoo.de", "icloud.com", "aol.com", "freenet.de",
            "posteo.de", "mail.de", "live.de", "online.de", "arcor.de");

    private Absender() {
    }

    public static Set<String> kennzeichen(String text) {
        var k = new LinkedHashSet<String>();
        if (text == null) return k;
        Matcher m = DOMAIN.matcher(text);
        while (m.find()) {
            String domain = m.group(1).toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
            if (!FREEMAIL.contains(domain)) k.add("web:" + domain);
        }
        m = IBAN.matcher(text);
        while (m.find()) k.add("iban:" + m.group(1).replaceAll("\\s", "").toUpperCase(Locale.ROOT));
        m = STEUERNUMMER.matcher(text);
        while (m.find()) k.add("stnr:" + m.group(1));
        m = TELEFON.matcher(text);
        while (m.find()) {
            String ziffern = m.group(1).replace("+49", "0").replaceAll("\\D", "");
            if (ziffern.length() >= 8) k.add("tel:" + ziffern);
        }
        return k;
    }
}
