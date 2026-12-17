package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZusammenfassungErstellenTest {

    final Map<DokumentId, DokumentDetail> dokumente = new HashMap<>();
    final Map<DokumentId, Zusammenfasser.Zusammenfassung> gespeichert = new HashMap<>();
    int aufrufe;
    Zusammenfasser modell = text -> {
        aufrufe++;
        return Optional.of(new Zusammenfasser.Zusammenfassung("Die Stadtwerke rechnen ab.", List.of("Guthaben 112,40 €")));
    };

    ZusammenfassungErstellen dienst() {
        return new ZusammenfassungErstellen(id -> Optional.ofNullable(dokumente.get(id)), modell, gespeichert::put);
    }

    DokumentId dokument(String text, boolean kannWeg) {
        var id = DokumentId.neu();
        dokumente.put(id, new DokumentDetail(id, "Brief", "abgelegt", Instant.now(), "daniel", Set.of(), List.of(), text, null, null,
                List.of(), null, null, "rechnung", null, kannWeg));
        return id;
    }

    @Test
    void langer_text_wird_zusammengefasst_und_gespeichert() {
        var id = dokument("Wort ".repeat(300), false);
        dienst().bearbeite(id.wert());
        assertThat(gespeichert.get(id).kurz()).isEqualTo("Die Stadtwerke rechnen ab.");
    }

    @Test
    void kurze_texte_werbung_und_unbekannte_dokumente_werden_uebersprungen() {
        dienst().bearbeite(dokument("kurzer Zettel", false).wert());
        dienst().bearbeite(dokument("Wort ".repeat(300), true).wert());
        dienst().bearbeite(DokumentId.neu().wert());
        assertThat(aufrufe).isZero();
        assertThat(gespeichert).isEmpty();
    }

    @Test
    void ohne_sprachmodell_passiert_nichts() {
        modell = null;
        dienst().bearbeite(dokument("Wort ".repeat(300), false).wert());
        assertThat(gespeichert).isEmpty();
    }

    @Test
    void nicht_erreichbares_modell_fuehrt_zur_wiederholung() {
        modell = text -> {
            throw new Sprachmodell.NichtErreichbar("aus");
        };
        var id = dokument("Wort ".repeat(300), false);
        assertThatThrownBy(() -> dienst().bearbeite(id.wert())).isInstanceOf(Sprachmodell.NichtErreichbar.class);
    }
}
