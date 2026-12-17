package de.hausakte.classification.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AbsenderTest {

    @Test
    void domain_aus_mail_und_webadresse() {
        assertThat(Absender.kennzeichen("E-Mail: info@Sonnenschein-Musterstadt.de  www.sonnenschein-musterstadt.de"))
                .containsExactly("web:sonnenschein-musterstadt.de");
    }

    @Test
    void freemail_domains_sind_kein_absender() {
        assertThat(Absender.kennzeichen("Kontakt: daniel@web.de, m@gmail.com, x@t-online.de, y@gmx.net")).isEmpty();
    }

    @Test
    void iban_ohne_leerzeichen_und_in_grossbuchstaben() {
        assertThat(Absender.kennzeichen("IBAN: de89 3704 0044 0532 0130 00 SWIFT")).containsExactly("iban:DE89370400440532013000");
    }

    @Test
    void steuernummer_und_telefonnummer() {
        assertThat(Absender.kennzeichen("Steuernummer 349/5901/0348  Tel: 0521-41-13 90"))
                .containsExactlyInAnyOrder("stnr:349/5901/0348", "tel:0521411390");
    }

    @Test
    void kurze_zahlen_sind_keine_telefonnummer() {
        assertThat(Absender.kennzeichen("Tel. 112")).isEmpty();
    }
}
