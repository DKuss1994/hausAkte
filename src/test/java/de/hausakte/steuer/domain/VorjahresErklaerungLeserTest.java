package de.hausakte.steuer.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class VorjahresErklaerungLeserTest {

    /** Nachgebaut nach dem Layout des ERiC-Ausdrucks (Werte erfunden). */
    public static final String AUSDRUCK = """
                                                                                                         Seite 1 von 3
                                              Hauptvordruck ESt 1 A
                                           10 Vorname
                                              Daniel
                                           22 Vorname
                                              Mia
                                           35 Einkommensersatzleistungen, die dem                                    1.500
            2025                                                                                         Seite 2 von 3
                                              Anlage Sonderausgaben
                                           7   - an politische Parteien (§§ 34g, 10b EStG)                            50
                                              Anlage N (Steuerpflichtige Person / Ehemann / Person A)
                                          29 aufgesucht an Tagen
                                                                                                                    200
                                          30 einfache Entfernung in Kilometern (auf volle Kilometer
                                                                                                                     15
                                            abgerundet)
                                          54   Art der Arbeitsmittel                                         Werkzeug
                                          54   Betrag                                                                    80
                                          56   Summe                                                                     80
                                          62   Bezeichnung                                                   Telefon
                                          62   Betrag                                                                   120
                                          64   Summe der weiteren Werbungskosten                                        120
                                              Anlage N (Ehefrau / Person B)
                                          30 einfache Entfernung in Kilometern (auf volle Kilometer
                                                                                                                      8
                                          58   Für die berufliche Tätigkeit steht ein anderer Arbeitsplatz zur          40
                                              Anlage AV
            """;

    @Test
    void liest_wiederkehrende_angaben_je_person() {
        var e = VorjahresErklaerungLeser.lies(AUSDRUCK.replaceFirst("Seite 1 von 3", "2025 Seite 1 von 3")).orElseThrow();
        assertThat(e.jahr()).isEqualTo(2025);
        assertThat(e.parteispenden()).isEqualTo(50_00);
        var a = e.person("Daniel").orElseThrow();
        assertThat(a.km()).isEqualTo(15);
        assertThat(a.tage()).isEqualTo(200);
        assertThat(a.werbungskosten()).isEqualTo(200_00);
        assertThat(a.lohnersatz()).isEqualTo(1_500_00);
        assertThat(a.posten()).containsExactly(new VorjahresErklaerungLeser.Posten("Werkzeug", 80_00),
                new VorjahresErklaerungLeser.Posten("Telefon", 120_00));
        var b = e.person("Mia").orElseThrow();
        assertThat(b.km()).isEqualTo(8);
        assertThat(b.homeofficeTage()).isEqualTo(40);
    }

    @Test
    void andere_dokumente_sind_keine_erklaerung() {
        assertThat(VorjahresErklaerungLeser.lies("Bescheid über Einkommensteuer")).isEmpty();
    }
}
