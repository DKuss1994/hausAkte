package de.hausakte.portal.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SicherungsstandTest {

    final Instant jetzt = Instant.parse("2026-12-16T08:00:00Z");

    @Test
    void frische_erfolgreiche_sicherung_ist_in_ordnung() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), true, "", false), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.GUT);
        assertThat(stand.text()).isEqualTo("Letzte Sicherung: 16.12.2026 03:00");
    }

    @Test
    void zeigt_ziel_und_freien_platz() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), true, "", false,
                "/mnt/sicherung/hausakte", 869L), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.GUT);
        assertThat(stand.text()).isEqualTo("Letzte Sicherung: 16.12.2026 03:00 nach /mnt/sicherung/hausakte · noch 869 GB frei");
    }

    @Test
    void wenig_platz_ist_eine_warnung() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), true, "", false,
                "/mnt/sicherung/hausakte", 12L), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.WARNUNG);
        assertThat(stand.hinweis()).contains("nur noch 12 GB");
    }

    @Test
    void sicherung_auf_derselben_platte_bekommt_einen_hinweis() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), true, "", true), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.HINWEIS);
        assertThat(stand.hinweis()).contains("Plattendefekt");
    }

    @Test
    void sicherung_aelter_als_zwei_tage_ist_eine_warnung() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-13T02:00:00Z"), true, "", false), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.WARNUNG);
        assertThat(stand.hinweis()).contains("3 Tagen");
    }

    @Test
    void fehlgeschlagene_sicherung_ist_eine_warnung_mit_grund() {
        var stand = Sicherungsstand.bewerte(new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), false,
                "Sicherungsziel /media/platte ist nicht erreichbar", false), jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.WARNUNG);
        assertThat(stand.hinweis()).contains("nicht erreichbar");
    }

    @Test
    void ohne_jede_sicherung_ist_eine_warnung() {
        var stand = Sicherungsstand.bewerte(null, jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.WARNUNG);
        assertThat(stand.text()).isEqualTo("Noch keine Sicherung");
    }
}
