package de.hausakte.dienstplan.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DienstplanTest {

    static final Dienstnamen NAMEN = new Dienstnamen(List.of("Nachtschicht 1", "Tagschicht 2 Spät", "Urlaub",
            "Freiwunsch - gesamt", "NORD Leitstelle"));

    static Rohzeile dienst(int index, int tag, int monat, Wochentag wt, String von, String bis, Integer std, String dienst) {
        return new Rohzeile(index, MonthDay.of(monat, tag), wt, ZeilenArt.DIENST, LocalTime.parse(von), LocalTime.parse(bis), std,
                "NORD Leitstelle", dienst, "NSL", null, Set.of(), null);
    }

    static Rohzeile urlaub(int index, int tag, int monat, Wochentag wt) {
        return new Rohzeile(index, MonthDay.of(monat, tag), wt, ZeilenArt.GANZTAGS, null, null, null, null, "Urlaub", null, null,
                Set.of(), null);
    }

    static PlanKopf kopf(Integer gesamt, Integer tage) {
        return new PlanKopf("Mustermann, Daniel", "999", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), true,
                gesamt, null, tage, null);
    }

    /** 04.12. Nacht 10:30, 08.12. Spät 9:00, 21.12. Urlaub; alle Tage des Monats als Datumszeilen gesehen. */
    static Rohtabelle dezember(List<Rohzeile> zeilen) {
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 31; t++) tage.add(MonthDay.of(12, t));
        return new Rohtabelle(zeilen, tage);
    }

    final Rohtabelle stimmig = dezember(List.of(
            dienst(3, 4, 12, Wochentag.FR, "19:00", "06:30", 630, "Nachtschicht 1"),
            dienst(7, 8, 12, Wochentag.DI, "14:30", "00:00", 540, "Tagschicht 2 Spät"),
            urlaub(20, 21, 12, Wochentag.MO)));

    @Test
    void stimmiger_plan_ist_sicher_und_berechnet_pausen() {
        var plan = Dienstplan.auswerten(kopf(1170, 2), stimmig, 2026, NAMEN);

        assertThat(plan.istSicher()).isTrue();
        assertThat(plan.hinweise()).isEmpty();
        assertThat(plan.zeilen()).extracting(DienstplanZeile::datum)
                .containsExactly(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 21));
        assertThat(plan.zeilen().get(0).pauseMin()).isEqualTo(60);
        assertThat(plan.zeilen().get(1).pauseMin()).isEqualTo(30);
        assertThat(plan.zeilen().get(2).pauseMin()).isNull();
    }

    @Test
    void nachtschicht_endet_am_folgetag() {
        var nacht = Dienstplan.auswerten(kopf(1170, 2), stimmig, 2026, NAMEN).zeilen().getFirst();
        assertThat(nacht.endeZeitpunkt()).isEqualTo(LocalDate.of(2026, 12, 5).atTime(6, 30));
        var spaet = Dienstplan.auswerten(kopf(1170, 2), stimmig, 2026, NAMEN).zeilen().get(1);
        assertThat(spaet.endeZeitpunkt()).isEqualTo(LocalDate.of(2026, 12, 9).atStartOfDay());
    }

    @Test
    void unmoegliche_pause_macht_zeit_und_stunden_unsicher() {
        // 14:30–00:00 sind 9:30 Std.; gelesen wurde 8:00 → 90 Minuten Pause gibt es nicht
        var plan = Dienstplan.auswerten(kopf(null, null), dezember(List.of(
                dienst(7, 8, 12, Wochentag.DI, "14:30", "00:00", 480, "Tagschicht 2 Spät"))), 2026, NAMEN);
        assertThat(plan.zeilen().getFirst().unsicher()).contains(Feld.ZEIT, Feld.STUNDEN);
        assertThat(plan.istSicher()).isFalse();
    }

    @Test
    void falsche_summe_wird_gemeldet() {
        var plan = Dienstplan.auswerten(kopf(1200, 2), stimmig, 2026, NAMEN);
        assertThat(plan.istSicher()).isFalse();
        assertThat(plan.hinweise()).anyMatch(h -> h.contains("19:30") && h.contains("20:00"));
    }

    @Test
    void falsche_anzahl_arbeitstage_wird_gemeldet() {
        var plan = Dienstplan.auswerten(kopf(1170, 3), stimmig, 2026, NAMEN);
        assertThat(plan.hinweise()).anyMatch(h -> h.contains("Arbeitstage"));
    }

    @Test
    void falscher_wochentag_macht_das_datum_unsicher() {
        var plan = Dienstplan.auswerten(kopf(null, null), dezember(List.of(
                dienst(3, 4, 12, Wochentag.SA, "19:00", "06:30", 630, "Nachtschicht 1"))), 2026, NAMEN);
        assertThat(plan.zeilen().getFirst().unsicher()).contains(Feld.DATUM);
    }

    @Test
    void fehlender_tag_im_zeitraum_wird_gemeldet() {
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 31; t++) if (t != 17) tage.add(MonthDay.of(12, t));
        var plan = Dienstplan.auswerten(kopf(null, null), new Rohtabelle(List.of(), tage), 2026, NAMEN);
        assertThat(plan.istSicher()).isFalse();
        assertThat(plan.hinweise()).anyMatch(h -> h.contains("17.12."));
    }

    @Test
    void unlesbares_datum_wird_aus_den_nachbarzeilen_ergaenzt() {
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 31; t++) tage.add(t == 5 ? null : MonthDay.of(12, t));
        var zeile = new Rohzeile(4, null, Wochentag.SA, ZeilenArt.DIENST, LocalTime.of(18, 0), LocalTime.of(6, 0), 660,
                "NORD Leitstelle", "Nachtschicht 1", "NSL", null, Set.of(), null);

        var plan = Dienstplan.auswerten(kopf(null, null), new Rohtabelle(List.of(zeile), tage), 2026, NAMEN);
        assertThat(plan.zeilen().getFirst().datum()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(plan.zeilen().getFirst().unsicher()).doesNotContain(Feld.DATUM);
    }

    @Test
    void ohne_zeitraum_bestimmen_die_wochentage_das_jahr() {
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 28; t++) tage.add(MonthDay.of(2, t));
        var zeile = new Rohzeile(0, MonthDay.of(2, 1), Wochentag.SO, ZeilenArt.DIENST, LocalTime.of(5, 0), LocalTime.of(14, 30),
                570, "NORD Leitstelle", "Tagschicht 2 Spät", null, null, Set.of(), null);
        var ohneZeitraum = new PlanKopf("Mustermann, Daniel", "999", null, null, true, null, null, null, LocalDate.of(2026, 1, 27));

        var plan = Dienstplan.auswerten(ohneZeitraum, new Rohtabelle(List.of(zeile), tage), 2025, NAMEN);
        assertThat(plan.zeilen().getFirst().datum()).isEqualTo(LocalDate.of(2026, 2, 1)); // 01.02.2026 war ein Sonntag
        assertThat(plan.von()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(plan.bis()).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    void dienstnamen_werden_auf_bekannte_namen_korrigiert_unbekannte_markiert() {
        var plan = Dienstplan.auswerten(kopf(null, null), dezember(List.of(
                dienst(3, 4, 12, Wochentag.FR, "19:00", "06:30", 630, "Nachtsehieht 1"),
                dienst(4, 5, 12, Wochentag.SA, "18:00", "06:00", 660, "REVALeiMlaie"))), 2026, NAMEN);
        assertThat(plan.zeilen().get(0).dienst()).isEqualTo("Nachtschicht 1");
        assertThat(plan.zeilen().get(1).unsicher()).contains(Feld.DIENST);
    }

    @Test
    void industriestunden_die_nicht_zur_gesamtzeit_passen_sind_nur_ein_hinweis() {
        var k = new PlanKopf("Mustermann, Daniel", "999", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), true, 1170,
                new BigDecimal("18.75"), 2, null);
        var plan = Dienstplan.auswerten(k, stimmig, 2026, NAMEN);
        assertThat(plan.hinweise()).anyMatch(h -> h.contains("Industrie"));
        assertThat(plan.istSicher()).as("die Zeilen selbst stimmen").isTrue();
    }

    @Test
    void korrektur_ueberschreibt_werte_und_hebt_die_markierung_auf() {
        var plan = Dienstplan.auswerten(kopf(1170, 2), dezember(List.of(
                dienst(3, 4, 12, Wochentag.FR, "19:00", "06:30", 630, "Nachtschicht 1"),
                dienst(7, 8, 12, Wochentag.DI, "14:30", "00:00", 480, "Tagschicht 2 Spät"))), 2026, NAMEN);
        assertThat(plan.istSicher()).isFalse();

        var korrigiert = plan.korrigieren(LocalDate.of(2026, 12, 8),
                new Korrektur("Tagschicht 2 Spät", "14:30", "00:00", "9:00", null));

        var zeile = korrigiert.zeilen().get(1);
        assertThat(zeile.stundenMin()).isEqualTo(540);
        assertThat(zeile.pauseMin()).isEqualTo(30);
        assertThat(zeile.korrigiert()).isTrue();
        assertThat(zeile.unsicher()).isEmpty();
        assertThat(korrigiert.istSicher()).isTrue();
    }

    @Test
    void ungueltige_korrektur_wird_mit_meldung_abgelehnt() {
        var plan = Dienstplan.auswerten(kopf(1170, 2), stimmig, 2026, NAMEN);
        assertThatThrownBy(() -> plan.korrigieren(LocalDate.of(2026, 12, 8), new Korrektur("Spät", "25:00", "00:00", "9:00", null)))
                .isInstanceOf(UngueltigeEingabe.class)
                .hasMessageContaining("Uhrzeit");
    }

    @Test
    void falsch_gelesenes_datum_wird_ueber_wochentag_und_nachbarn_korrigiert() {
        // gelesen „14.12. Fr“ – der 14.12.2026 ist ein Montag; Nachbarn 10.12. und 12.12. → gemeint ist der 11.12.
        var tage = new ArrayList<MonthDay>();
        for (int t = 1; t <= 31; t++) tage.add(t == 11 ? MonthDay.of(12, 14) : MonthDay.of(12, t));
        var zeile = new Rohzeile(10, MonthDay.of(12, 14), Wochentag.FR, ZeilenArt.DIENST, LocalTime.of(14, 30), LocalTime.of(0, 0),
                540, "NORD Leitstelle", "Tagschicht 2 Spät", null, null, Set.of(), null);

        var plan = Dienstplan.auswerten(kopf(null, null), new Rohtabelle(List.of(zeile), tage), 2026, NAMEN);
        assertThat(plan.zeilen().getFirst().datum()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(plan.zeilen().getFirst().unsicher()).doesNotContain(Feld.DATUM);
        assertThat(plan.hinweise()).noneMatch(h -> h.contains("doppelt") || h.contains("11.12."));
    }
}
