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

    final Sicherungsstatus frisch = new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), true, "", false);
    final Pruefstatus geprueft = new Pruefstatus(Instant.parse("2026-12-13T03:00:00Z"), true, "ok");
    final Pruefstatus probe = new Pruefstatus(Instant.parse("2026-12-01T03:30:00Z"), true, "ok");

    @Test
    void geprueft_und_probe_wiederhergestellt_ist_gut() {
        var stand = Sicherungsstand.bewerte(frisch, geprueft, probe, jetzt);
        assertThat(stand.stufe()).isEqualTo(Sicherungsstand.Stufe.GUT);
        assertThat(stand.text()).endsWith(" · geprüft 13.12.2026 · Probe-Wiederherstellung 01.12.2026");
    }

    @Test
    void fehlgeschlagene_pruefung_oder_probe_ist_eine_warnung() {
        var kaputt = new Pruefstatus(Instant.parse("2026-12-13T03:00:00Z"), false, "restic check meldet Fehler: pack xyz");
        assertThat(Sicherungsstand.bewerte(frisch, kaputt, probe, jetzt).stufe()).isEqualTo(Sicherungsstand.Stufe.WARNUNG);
        assertThat(Sicherungsstand.bewerte(frisch, geprueft, kaputt, jetzt).hinweis()).contains("pack xyz");
    }

    @Test
    void fehlende_oder_ueberfaellige_pruefung_ist_ein_hinweis() {
        assertThat(Sicherungsstand.bewerte(frisch, null, null, jetzt).hinweis()).contains("--zeitplan");
        var alt = new Pruefstatus(Instant.parse("2026-11-01T03:00:00Z"), true, "ok");
        assertThat(Sicherungsstand.bewerte(frisch, alt, probe, jetzt).stufe()).isEqualTo(Sicherungsstand.Stufe.HINWEIS);
        assertThat(Sicherungsstand.bewerte(frisch, geprueft, alt, jetzt).hinweis()).contains("überfällig");
    }

    @Test
    void eine_kaputte_sicherung_bleibt_die_wichtigste_meldung() {
        var fehlgeschlagen = new Sicherungsstatus(Instant.parse("2026-12-16T02:00:00Z"), false, "Platte fehlt", false);
        assertThat(Sicherungsstand.bewerte(fehlgeschlagen, geprueft, probe, jetzt).hinweis()).isEqualTo("Platte fehlt");
    }
}
