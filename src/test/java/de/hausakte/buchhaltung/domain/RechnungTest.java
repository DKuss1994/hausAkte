package de.hausakte.buchhaltung.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RechnungTest {

    final Rechnung.Firma firma = new Rechnung.Firma("Daniel Muster", "Musterweg 1\n12345 Musterstadt", "123/456/78901", "", "", "", "", true);
    final Rechnung.Kunde kunde = new Rechnung.Kunde(UUID.randomUUID(), "Beispiel GmbH", "Hauptstr. 2\n12345 Musterstadt", null);

    Rechnung rechnung(String zeitraum, Rechnung.Position... p) {
        return new Rechnung(UUID.randomUUID(), null, kunde, null, zeitraum, Rechnung.Status.ENTWURF, null, null, null, List.of(p));
    }

    @Test
    void summe_aus_menge_mal_einzelpreis_kaufmaennisch_gerundet() {
        var r = rechnung("März 2026", new Rechnung.Position(1, "Beratung", new BigDecimal("2.5"), "Std.", 60_00),
                new Rechnung.Position(2, "Fahrt", new BigDecimal("1"), "", 12_35));
        assertThat(r.summeCent()).isEqualTo(162_35);
        assertThat(new Rechnung.Position(1, "x", new BigDecimal("0.333"), "", 10_00).betragCent()).isEqualTo(3_33);
    }

    @Test
    void pflichtangaben_nach_paragraf_14() {
        assertThat(rechnung("März 2026", new Rechnung.Position(1, "Beratung", BigDecimal.ONE, "", 100_00)).fehlendeAngaben(firma)).isEmpty();
        var ohneZeitraum = rechnung("", new Rechnung.Position(1, "Beratung", BigDecimal.ONE, "", 100_00));
        assertThat(ohneZeitraum.fehlendeAngaben(firma)).containsExactly("Zeitpunkt bzw. Zeitraum der Leistung");
        var ohneSteuernummer = new Rechnung.Firma("A", "B", "", "", "", "", "", true);
        assertThat(rechnung("x").fehlendeAngaben(ohneSteuernummer)).contains("Steuernummer (Einstellungen)",
                "mindestens eine Position (Menge und Art der Leistung)");
    }

    @Test
    void rechnungsnummern_fortlaufend_je_jahr() {
        assertThat(Rechnungsnummer.format(2026, 1)).isEqualTo("2026-001");
        assertThat(Rechnungsnummer.format(2026, 123)).isEqualTo("2026-123");
    }

    @Test
    void storno_buchung_hebt_auf_und_verweist() {
        var b = new Buchung(UUID.randomUUID(), LocalDate.of(2026, 3, 1), Kategorie.SOFTWARE, 49_99, "Lizenz", null, null, null, null, "daniel");
        var s = b.storno(UUID.randomUUID(), LocalDate.of(2026, 3, 2), "daniel");
        assertThat(b.gewinnwirkung() + s.gewinnwirkung()).isZero();
        assertThat(s.stornoZu()).isEqualTo(b.id());
        assertThatThrownBy(() -> new Buchung(UUID.randomUUID(), LocalDate.now(), Kategorie.SOFTWARE, 0, "x", null, null, null, null, "d"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
