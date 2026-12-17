package de.hausakte.shared;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DeutschesFormatTest {

    @Test
    void datum_und_uhrzeit_in_deutscher_zeit() {
        // 23:30 UTC im Winter = 00:30 in Deutschland am nächsten Tag
        assertThat(DeutschesFormat.datumZeit(Instant.parse("2026-12-31T23:30:00Z"))).isEqualTo("01.01.2027 00:30");
    }

    @Test
    void dateigroesse_lesbar() {
        assertThat(DeutschesFormat.groesse(512)).isEqualTo("512 Bytes");
        assertThat(DeutschesFormat.groesse(1_536)).isEqualTo("1,5 KB");
        assertThat(DeutschesFormat.groesse(2_621_440)).isEqualTo("2,5 MB");
    }
}
