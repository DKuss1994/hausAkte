package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Stapelablage;
import de.hausakte.classification.domain.ErkennungTest;
import de.hausakte.jobs.Prioritaet;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StapelPruefenTest {

    final UUID stapel = UUID.randomUUID();
    final Map<DokumentId, String> texte = new HashMap<>();
    final List<DokumentId> reihenfolge = new ArrayList<>();
    final List<List<DokumentId>> zusammengefuehrt = new ArrayList<>();
    final List<UUID> erkennungEingereiht = new ArrayList<>();
    final List<Klaerung> klaerungen = new ArrayList<>();
    boolean abgeschlossen;

    DokumentId foto(String text) {
        var id = DokumentId.neu();
        texte.put(id, text);
        reihenfolge.add(id);
        return id;
    }

    StapelPruefen pruefen() {
        var ablage = new Stapelablage() {
            @Override public Optional<UUID> stapelVon(DokumentId d) { return Optional.of(stapel); }
            @Override public List<DokumentId> imStapel(UUID s) { return reihenfolge; }
            @Override public boolean stapelVerarbeitet(UUID s) { return true; }
            @Override public void stapelAbschliessen(UUID s) { abgeschlossen = true; }
            @Override public void zusammenfuehren(List<DokumentId> ids) { zusammengefuehrt.add(ids); }
        };
        return new StapelPruefen(ablage,
                id -> Optional.of(new DokumentDetail(id, "foto", "fertig", Instant.now(), "daniel", Set.of(), List.of(), texte.get(id),
                        null, null, List.of(), 90.0, null)),
                () -> ErkennungTest.ARTEN,
                (schritt, dokument, prioritaet) -> {
                    assertThat(schritt).isEqualTo(DokumentErkennen.SCHRITT);
                    assertThat(prioritaet).isEqualTo(Prioritaet.NEU);
                    erkennungEingereiht.add(dokument);
                },
                new KlaerungRepository() {
                    @Override public void speichern(Klaerung k) { klaerungen.add(k); }
                    @Override public Optional<Klaerung> finde(UUID id) { return Optional.empty(); }
                    @Override public List<Klaerung> offene() { return klaerungen; }
                    @Override public Optional<Klaerung> offeneFuer(DokumentId d) { return Optional.empty(); }
                });
    }

    @Test
    void zusammengehoerige_fotos_werden_zusammengefuehrt_der_rest_einzeln_erkannt() {
        var a = foto("Stadt Musterstadt Aktenzeichen: AZ-4711 Sehr geehrter Herr Mustermann Seite 1 von 2");
        var b = foto("Aktenzeichen: AZ-4711 Hinweise Seite 2 von 2");
        var c = foto("Lohn- und Gehaltsabrechnung Nettoverdienst Gesamtbrutto");

        pruefen().bearbeite(stapel);

        assertThat(abgeschlossen).isTrue();
        assertThat(zusammengefuehrt).containsExactly(List.of(a, b));
        assertThat(erkennungEingereiht).containsExactly(c.wert());
    }

    @Test
    void drei_seiten_werden_ein_dokument() {
        var a = foto("Seite 1 von 3");
        var b = foto("Seite 2 von 3");
        var c = foto("Seite 3 von 3");
        pruefen().bearbeite(stapel);
        assertThat(zusammengefuehrt).containsExactly(List.of(a, b, c));
        assertThat(erkennungEingereiht).isEmpty();
    }

    @Test
    void unsicheres_paar_fuehrt_zur_frage_und_das_zweite_foto_wartet_auf_die_antwort() {
        var a = foto("Kundennummer 123D456789 Ihre Bestellung");
        var b = foto("Kundennummer 123D456789 Liefertermine");

        pruefen().bearbeite(stapel);

        assertThat(zusammengefuehrt).isEmpty();
        assertThat(erkennungEingereiht).containsExactly(a.wert());
        assertThat(klaerungen).singleElement().satisfies(k -> {
            assertThat(k.dokument()).isEqualTo(b);
            assertThat(k.frage()).isEqualTo("Gehört dieses Foto zum Foto davor?");
            assertThat(k.vorschlaege()).extracting("art").containsExactly(StapelPruefen.ZUSAMMEN + a, StapelPruefen.GETRENNT);
        });
    }

    @Test
    void einzelnes_foto_wird_direkt_erkannt() {
        var a = foto("irgendwas");
        pruefen().bearbeite(stapel);
        assertThat(erkennungEingereiht).containsExactly(a.wert());
        assertThat(abgeschlossen).isTrue();
    }
}
