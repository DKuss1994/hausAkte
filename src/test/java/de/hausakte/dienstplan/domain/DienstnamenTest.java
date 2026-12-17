package de.hausakte.dienstplan.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DienstnamenTest {

    final Dienstnamen namen = new Dienstnamen(List.of("Nachtschicht 1", "Tagschicht 1", "Tagschicht 1 Wochenende",
            "Tagschicht 2 Früh", "Tagschicht 2 Spät", "Urlaub", "Freiwunsch - gesamt", "Freiwunsch - tags", "NORD Leitstelle",
            "NORD Leitstelle 2025"));

    @Test
    void korrigiert_typische_ocr_fehler_zum_bekannten_namen() {
        assertThat(namen.finde("Nachtsehieht 1")).contains("Nachtschicht 1");
        assertThat(namen.finde("7agschicht 2 Spät")).contains("Tagschicht 2 Spät");
        assertThat(namen.finde("Tagschicht2 Spät")).contains("Tagschicht 2 Spät");
    }

    @Test
    void ignoriert_muell_hinter_dem_namen() {
        assertThat(namen.finde("Nachtsehieht 1__ _____ einen En HH mn m")).contains("Nachtschicht 1");
    }

    @Test
    void waehlt_den_laengsten_passenden_namen() {
        assertThat(namen.finde("Tagschicht 1 Wochenende")).contains("Tagschicht 1 Wochenende");
        assertThat(namen.finde("Tagschicht 1")).contains("Tagschicht 1");
        assertThat(namen.finde("NORD Leitstelle 2025")).contains("NORD Leitstelle 2025");
    }

    @Test
    void unbekanntes_bleibt_unbekannt() {
        assertThat(namen.finde("REVALeiMlaie")).isEmpty();
        assertThat(namen.finde("Sonderdienst Weihnachtsmarkt")).isEmpty();
    }
}
