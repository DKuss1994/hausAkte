package de.hausakte.steuer.application;

import de.hausakte.steuer.domain.Steuerposten.Kategorie;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SteuerbelegeSammelnTest {

    final UUID id = UUID.randomUUID();
    final List<SteuerbelegeSammeln.Posten> gespeichert = new ArrayList<>();
    String art = "kita-schule", text = "Elternbeitrag Kindertagesstätte 2026";

    SteuerbelegeSammeln.Ablage ablage = new SteuerbelegeSammeln.Ablage() {
        @Override
        public Optional<SteuerbelegeSammeln.Beleg> beleg(UUID d) {
            return Optional.of(new SteuerbelegeSammeln.Beleg(id, art, text, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 2), Optional.empty()));
        }

        @Override
        public void ersetzen(UUID d, String a, List<SteuerbelegeSammeln.Posten> neu) {
            gespeichert.clear();
            gespeichert.addAll(neu);
        }
    };

    @Test
    void gelesener_betrag_wird_posten_des_jahres() {
        new SteuerbelegeSammeln(ablage, (b, k) -> List.of(new SteuerbelegeSammeln.Gelesen(Kategorie.KINDERBETREUUNG, 1_800_00, 2026, "Elternbeitrag")))
                .bearbeite(id);
        assertThat(gespeichert).singleElement().satisfies(p -> {
            assertThat(p.jahr()).isEqualTo(2026);
            assertThat(p.cent()).isEqualTo(1_800_00);
            assertThat(p.status()).isEqualTo(SteuerbelegeSammeln.Posten.VORSCHLAG);
        });
    }

    @Test
    void falsche_kategorie_wird_verworfen_jahr_laut_beleg_uebernommen() {
        new SteuerbelegeSammeln(ablage, (b, k) -> List.of(
                new SteuerbelegeSammeln.Gelesen(Kategorie.SPENDE, 50_00, 2026, "erfunden"),
                new SteuerbelegeSammeln.Gelesen(Kategorie.KINDERBETREUUNG, 100_00, 2025, "Beitrag Dezember 2025"))).bearbeite(id);
        assertThat(gespeichert).singleElement().satisfies(p -> {
            assertThat(p.kategorie()).isEqualTo(Kategorie.KINDERBETREUUNG);
            assertThat(p.jahr()).isEqualTo(2025);
        });
    }

    @Test
    void irrelevante_belege_fragen_das_sprachmodell_nicht() {
        art = "rechnung";
        text = "Mobilfunk Rechnung";
        new SteuerbelegeSammeln(ablage, (b, k) -> { throw new AssertionError("nicht fragen"); }).bearbeite(id);
        assertThat(gespeichert).isEmpty();
    }

    @Test
    void ohne_sprachmodell_wird_der_gesamtbetrag_gesucht() {
        text = "Kita Elternbeitrag\nGesamtbetrag 2.160,00 €";
        new SteuerbelegeSammeln(ablage, null).bearbeite(id);
        assertThat(gespeichert).singleElement().satisfies(p -> assertThat(p.cent()).isEqualTo(2_160_00));
    }
}
