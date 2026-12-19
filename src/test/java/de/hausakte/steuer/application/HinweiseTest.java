package de.hausakte.steuer.application;

import de.hausakte.steuer.domain.Angaben;
import de.hausakte.steuer.domain.Berechnung;
import de.hausakte.steuer.domain.Steuerregeln2026;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class HinweiseTest {

    @Test
    void fehlende_monate_eines_abgeschlossenen_jahres() {
        assertThat(SteuerAusfuellhilfe.fehlendeMonate(Set.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), 2025)).containsExactly("Dezember");
        assertThat(SteuerAusfuellhilfe.fehlendeMonate(Set.of(11, 12), 2025)).hasSize(10).startsWith("Januar");
        assertThat(SteuerAusfuellhilfe.fehlendeMonate(Set.of(), 2999)).isEmpty(); // Zukunft: nichts fehlt
    }

    @Test
    void gehalt_gegen_lohnsteuerbescheinigung() {
        Map<Integer, Long> monate = new HashMap<>();
        for (int m = 1; m <= 12; m++) monate.put(m, 3_000_00L);
        assertThat(SteuerAusfuellhilfe.gehaltHinweis(monate, 36_000_00L, 2025)).contains("12 Monate", "passt");

        monate.remove(12);
        monate.put(11, null);
        String h = SteuerAusfuellhilfe.gehaltHinweis(monate, 36_000_00L, 2025);
        assertThat(h).contains("es fehlen Dezember", "1 ohne lesbares Brutto", "Abweichung 6.000,00 €");
        assertThat(SteuerAusfuellhilfe.gehaltHinweis(Map.of(), null, 2025)).isNull();
    }

    @Test
    void krankheitskosten_lohnen_erst_ueber_der_zumutbaren_belastung() {
        var b = new Berechnung(new Steuerregeln2026());
        var p = new Angaben.Person("A", 31_230_00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0); // Einkünfte 30 000
        var wenig = new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 300_00, 0, 0);
        assertThat(SteuerAusfuellhilfe.krankheitHinweis(b.vergleiche(wenig), wenig)).contains("erst über der zumutbaren Belastung von etwa 1.647 €");
        var viel = new Angaben(2026, List.of(p), 0, 0, 0, 0, 0, 3_000_00, 0, 0);
        assertThat(SteuerAusfuellhilfe.krankheitHinweis(b.vergleiche(viel), viel)).contains("1.353 € wirken sich aus");
    }
}
