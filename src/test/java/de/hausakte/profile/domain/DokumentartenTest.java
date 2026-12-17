package de.hausakte.profile.domain;

import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DokumentartenTest {

    static Dokumentart art(String schluessel, String name, String ziel) {
        return new Dokumentart(schluessel, name, List.of("Stichwort"), List.of(), ziel, false, null);
    }

    @Test
    void findet_art_ueber_den_schluessel() {
        var arten = new Dokumentarten(List.of(art("rechnung", "Rechnung", "Haushalt/Rechnungen")));
        assertThat(arten.finde("rechnung")).hasValueSatisfying(a -> assertThat(a.name()).isEqualTo("Rechnung"));
        assertThat(arten.finde("gibtsnicht")).isEmpty();
    }

    @Test
    void schluessel_muessen_eindeutig_und_einfach_sein() {
        assertThatThrownBy(() -> new Dokumentarten(List.of(art("rechnung", "A", "x"), art("rechnung", "B", "y"))))
                .isInstanceOf(ProfilFehler.class).hasMessageContaining("rechnung");
        assertThatThrownBy(() -> new Dokumentarten(List.of(art("Rech nung", "A", "x"))))
                .isInstanceOf(ProfilFehler.class).hasMessageContaining("Schlüssel");
    }

    @Test
    void name_und_zielordner_sind_pflicht() {
        assertThatThrownBy(() -> new Dokumentarten(List.of(art("a", " ", "x")))).isInstanceOf(ProfilFehler.class);
        assertThatThrownBy(() -> new Dokumentarten(List.of(art("a", "A", " ")))).isInstanceOf(ProfilFehler.class);
    }

    @Test
    void art_die_weg_kann_braucht_keinen_zielordner() {
        var werbung = new Dokumentart("werbung", "Werbung", List.of("Rabatt"), List.of(), null, true, null);
        assertThat(new Dokumentarten(List.of(werbung)).finde("werbung").orElseThrow().kannWeg()).isTrue();
    }

    @Test
    void sonstiges_gibt_es_immer() {
        var arten = new Dokumentarten(List.of(art("rechnung", "Rechnung", "Haushalt/Rechnungen")));
        assertThat(arten.finde(Dokumentarten.SONSTIGES)).isPresent();
        assertThat(arten.alle()).extracting(Dokumentart::schluessel).containsExactly("rechnung", "sonstiges");
    }
}
