package de.hausakte.steuer.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Rechenbeispiele aus docs/steuer/2026.md. */
class BerechnungTest {

    final Steuerregeln2026 r = new Steuerregeln2026();
    final Berechnung b = new Berechnung(r);

    @ParameterizedTest
    @CsvSource({"0,0", "12348,0", "15000,435", "17799,1034", "40000,7209", "69878,18213", "100000,30864", "300000,115529"})
    void grundtarif_2026(long zvE, long est) {
        assertThat(r.tarif(zvE)).isEqualTo(est);
    }

    @ParameterizedTest
    @CsvSource({"40000,3140", "69878,11302", "100000,21096"})
    void splittingtarif_2026(long zvE, long est) {
        assertThat(b.tarifEuro(zvE, 2)).isEqualTo(est);
    }

    @Test
    void soli_mit_milderungszone() {
        assertThat(Berechnung.soli(30_864_00, 20_350_00)).isEqualTo(1_251_17);
        assertThat(Berechnung.soli(20_350_00, 20_350_00)).isZero();
        assertThat(Berechnung.soli(100_000_00, 20_350_00)).isEqualTo(5_500_00); // voller Satz
    }

    @Test
    void progressionsvorbehalt_erhoeht_den_satz() {
        long ohne = b.steuer(40_000_00, 0, 1);
        long mit = b.steuer(40_000_00, 10_000_00, 1);
        assertThat(ohne).isEqualTo(7_209_00);
        // Satz aus 50 000 € = 10 548 / 50 000 → 40 000 × 0,21096 = 8 438 €
        assertThat(mit).isEqualTo(8_438_00);
    }

    Angaben.Person arbeitnehmer(String name, long brutto, long lohnsteuer) {
        return new Angaben.Person(name, brutto, lohnsteuer, 0, brutto * 93 / 1000, brutto * 93 / 1000,
                brutto * 85 / 1000, brutto * 18 / 1000, brutto * 13 / 1000, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void pauschbetrag_wenn_werbungskosten_kleiner() {
        var p = new Angaben.Person("A", 30_000_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 15, 200, 0, 0, 0); // 1 140 € Fahrten
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 0, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Pauschbetrag") && s.cent() == -1_230_00);
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Summe der Einkünfte") && s.cent() == 28_770_00);
    }

    @Test
    void entfernungspauschale_ab_dem_ersten_kilometer() {
        var p = new Angaben.Person("A", 30_000_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 25, 200, 0, 0, 0); // 25 × 200 × 0,38 = 1 900 €
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 0, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Summe der Einkünfte") && s.cent() == 28_100_00);
    }

    @Test
    void gewerkschaft_zusaetzlich_zum_pauschbetrag() {
        var p = new Angaben.Person("A", 30_000_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 200_00, 0);
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 0, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Summe der Einkünfte") && s.cent() == 28_570_00);
    }

    @Test
    void kinderbetreuung_80_prozent_und_paragraf_35a() {
        var p = new Angaben.Person("A", 40_000_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        var e = b.vergleiche(new Angaben(2026, List.of(p), 1, 12, 3_000_00, 420_00, 180_00, 0, 0, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Kinderbetreuung") && s.cent() == -2_400_00);
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("§ 35a") && s.cent() == -120_00);
    }

    @Test
    void zusammenveranlagung_ist_bei_ungleichem_einkommen_guenstiger() {
        var a = new Angaben(2026, List.of(arbeitnehmer("A", 60_000_00, 9_000_00), arbeitnehmer("B", 10_000_00, 0)), 0, 0, 0, 0, 0, 0, 0, 0);
        var v = b.vergleiche(a);
        assertThat(v.besser().veranlagung()).isEqualTo(Berechnung.Veranlagung.ZUSAMMEN);
        assertThat(v.vorteil()).isPositive();
        assertThat(v.zusammen().erstattung()).isEqualTo(v.zusammen().gezahlt() - v.zusammen().steuerGesamt());
    }

    @Test
    void kindergeld_bleibt_bei_normalem_einkommen_guenstiger() {
        var a = new Angaben(2026, List.of(arbeitnehmer("A", 40_000_00, 0), arbeitnehmer("B", 20_000_00, 0)), 1, 12, 0, 0, 0, 0, 0, 0);
        assertThat(b.vergleiche(a).zusammen().kinderfreibetragGuenstiger()).isFalse();
        var reich = new Angaben(2026, List.of(arbeitnehmer("A", 150_000_00, 0), arbeitnehmer("B", 80_000_00, 0)), 1, 12, 0, 0, 0, 0, 0, 0);
        assertThat(b.vergleiche(reich).zusammen().kinderfreibetragGuenstiger()).isTrue();
    }

    @Test
    void zumutbare_belastung_stufenweise() {
        // Ehepaar, 1 Kind, Gesamtbetrag 60 000 €: 2 % von 15 340 + 3 % von 35 790 + 4 % von 8 870 = 306,80 + 1 073,70 + 354,80
        assertThat(Berechnung.zumutbareBelastung(60_000_00, 1, true)).isEqualTo(1_735_30);
        assertThat(Berechnung.zumutbareBelastung(10_000_00, 0, false)).isEqualTo(500_00);
    }

    @Test
    void krankheitskosten_nur_ueber_der_zumutbaren_belastung() {
        var p = new Angaben.Person("A", 31_230_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0); // Einkünfte 30 000
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 3_000_00, 0, 0)).zusammen();
        // zumutbar: 5 % von 15 340 + 6 % von 14 660 = 767 + 879,60 = 1 646,60 → abziehbar 1 353,40
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Außergewöhnliche") && s.cent() == -1_353_40);
    }

    @Test
    void spenden_hoechstens_20_prozent() {
        var p = new Angaben.Person("A", 11_230_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0); // Einkünfte 10 000
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 5_000_00, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Spenden") && s.cent() == -2_000_00);
    }

    @Test
    void parteispende_halb_von_der_steuer() {
        var p = new Angaben.Person("A", 40_000_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 0, 120_00)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("§ 34g") && s.cent() == -60_00);
    }

    @Test
    void verlust_aus_selbststaendigkeit_mindert_die_einkuenfte() {
        var p = new Angaben.Person("A", 30_000_00, 0, 0, 0, 0, 0, 0, 0, 0, -2_000_00, 0, 0, 0, 0, 0);
        var e = b.vergleiche(new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 0, 0, 0)).zusammen();
        assertThat(e.schritte()).anyMatch(s -> s.text().contains("Summe der Einkünfte") && s.cent() == 26_770_00);
    }
}
