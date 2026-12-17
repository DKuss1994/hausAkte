package de.hausakte.archive.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SuchanfrageTest {

    final LocalDate heute = LocalDate.of(2026, 12, 15);

    @Test
    void leere_eingaben_werden_zu_keinem_filter() {
        var a = Suchanfrage.aus("  Gehalt  ", "", " ", "", "", "", "", "", heute);
        assertThat(a.text()).isEqualTo("Gehalt");
        assertThat(a.art()).isNull();
        assertThat(a.von()).isNull();
        assertThat(a.hatFilter()).isFalse();
        assertThat(a.sortierung()).isEqualTo(Suchanfrage.Sortierung.RELEVANZ);
    }

    @Test
    void ohne_suchtext_wird_nach_datum_sortiert() {
        assertThat(Suchanfrage.aus("", "", "", "rechnung", "", "", "", "", heute).sortierung())
                .isEqualTo(Suchanfrage.Sortierung.DATUM);
    }

    @Test
    void vertauschter_zeitraum_wird_umgedreht_und_ungueltige_daten_ignoriert() {
        var a = Suchanfrage.aus("", "", "", "", "2026-12-31", "2026-01-01", "", "", heute);
        assertThat(a.von()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(a.bis()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(Suchanfrage.aus("", "", "", "", "kaputt", "", "", "", heute).von()).isNull();
    }

    @Test
    void schnellfilter() {
        var monat = Suchanfrage.aus("", "", "", "", "", "", "", "diesen-monat", heute);
        assertThat(monat.von()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(monat.bis()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(Suchanfrage.aus("", "", "", "", "", "", "", "unbestaetigt", heute).status())
                .containsExactlyInAnyOrder(Status.BITTE_BESTAETIGEN, Status.KLAERUNG_NOETIG);
        assertThat(Suchanfrage.aus("", "", "", "", "", "", "", "neu", heute).sortierung())
                .isEqualTo(Suchanfrage.Sortierung.HINZUGEFUEGT);
    }

    @Test
    void ausschnitt_hebt_treffer_hervor_und_entschaerft_html() {
        String roh = "Ihre \u0001Abrechnung\u0002 <script>alert(1)</script> & mehr";
        assertThat(Suchanfrage.ausschnittAlsHtml(roh))
                .isEqualTo("Ihre <mark>Abrechnung</mark> &lt;script&gt;alert(1)&lt;/script&gt; &amp; mehr");
    }
}
