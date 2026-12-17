package de.hausakte.dienstplan.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.domain.Dienstnamen;
import de.hausakte.dienstplan.domain.Dienstplan;
import de.hausakte.dienstplan.domain.Feld;
import de.hausakte.dienstplan.domain.Korrektur;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.processing.Bereich;
import de.hausakte.processing.Seite;
import de.hausakte.processing.Wort;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DienstplanAuswertungTest {

    static final String TEXT = """
            Dienstplanauskunft für Mustermann, Daniel [999] 01.12.2026 - 31.12.2026
            Gesamtzeit: %s Arbeitstage: 2
            """;

    final DokumentId id = DokumentId.neu();
    final PersonId daniel = PersonId.neu();
    final Map<DokumentId, Dienstplan> gespeichert = new HashMap<>();
    final List<PersonId> zugeordnet = new ArrayList<>();
    /** Lesungen je Zelle: Schlüssel = linke Kante des Bereichs (ohne Rand). */
    final Map<Integer, List<String>> lesungen = new HashMap<>();
    final List<Integer> nachgelesen = new ArrayList<>();
    String gesamtzeit = "19.30";
    List<Wort> woerter;

    static List<Wort> zeile(int y, double stdKonfidenz, String... texte) {
        int[] x = {150, 320, 450, 900, 1100, 1220, 2100};
        var liste = new ArrayList<Wort>();
        for (int i = 0; i < texte.length; i++) {
            double k = i == 3 ? stdKonfidenz : 95;
            liste.add(new Wort(texte[i], k, x[i], y, 18 * texte[i].length(), 36, 1, 1, y));
        }
        return liste;
    }

    /** Alle 31 Tage; am 04.12. Nacht (10:30), am 08.12. Spät mit der gegebenen Stundenlesung. */
    List<Wort> plan(String stundenAm8, double konfidenz) {
        var w = new ArrayList<Wort>();
        for (int t = 1; t <= 31; t++) {
            int y = 300 + t * 50;
            String datum = "%02d.12".formatted(t);
            String tag = LocalDate.of(2026, 12, t).getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMAN).substring(0, 2);
            if (t == 4) w.addAll(zeile(y, 95, datum, tag, "19:00-06:30", "10:30", "Nachtschicht", "1"));
            else if (t == 8) w.addAll(zeile(y, konfidenz, datum, tag, "14:30-00:00", stundenAm8, "Tagschicht", "2", "Spät"));
            else w.addAll(zeile(y, 95, datum, tag));
        }
        return w;
    }

    DienstplanAuswertung auswertung() {
        var detail = new DokumentDetail(id, "x", "fertig", Instant.parse("2026-11-20T10:00:00Z"), "daniel", Set.of(), List.of(),
                TEXT.formatted(gesamtzeit), null, null, List.of(), null, null);
        return new DienstplanAuswertung(
                gesucht -> Optional.of(detail),
                dokument -> List.of(new Seite(1, "seiten/x/1.jpg", woerter)),
                (bild, bereich, erlaubt) -> {
                    nachgelesen.add(bereich.links());
                    return lesungen.getOrDefault(bereich.links() + 8, List.of());
                },
                new DienstplanRepository() {
                    @Override public void speichern(DokumentId d, Dienstplan p) { gespeichert.put(d, p); }
                    @Override public Optional<Dienstplan> finde(DokumentId d) { return Optional.ofNullable(gespeichert.get(d)); }
                    @Override public List<Eintrag> alle() { return List.of(); }
                },
                () -> List.of(new PersonAnsicht(daniel, "Daniel Mustermann", false), new PersonAnsicht(PersonId.neu(), "Mia Mustermann", false)),
                (d, person) -> zugeordnet.add(person),
                new Dienstnamen(List.of("Nachtschicht 1", "Tagschicht 2 Spät")));
    }

    Dienstplan ergebnis() {
        return gespeichert.get(id);
    }

    @Test
    void stimmiger_plan_wird_gespeichert_und_der_person_zugeordnet() {
        woerter = plan("09:00", 95);
        auswertung().bearbeite(id.wert());

        assertThat(ergebnis().istSicher()).isTrue();
        assertThat(ergebnis().zeilen()).hasSize(2);
        assertThat(zugeordnet).containsExactly(daniel);
        assertThat(nachgelesen).as("nichts unsicher, also nichts nachgelesen").isEmpty();
    }

    @Test
    void unsichere_stunden_werden_nachgelesen_und_per_mehrheit_korrigiert() {
        woerter = plan("08:00", 45); // 08:00 ergäbe 90 Minuten Pause – unmöglich
        lesungen.put(900, List.of("09:00", "09:00", "08:00", "9:00", "0900", "09.00"));
        auswertung().bearbeite(id.wert());

        var zeile = ergebnis().zeile(LocalDate.of(2026, 12, 8));
        assertThat(zeile.stundenMin()).isEqualTo(540);
        assertThat(zeile.unsicher()).isEmpty();
        assertThat(ergebnis().istSicher()).isTrue();
    }

    @Test
    void ohne_klare_mehrheit_bleibt_die_zelle_markiert() {
        woerter = plan("08:00", 45);
        lesungen.put(900, List.of("07:00", "08:00", "unleserlich"));
        auswertung().bearbeite(id.wert());

        assertThat(ergebnis().zeile(LocalDate.of(2026, 12, 8)).unsicher()).contains(Feld.STUNDEN);
        assertThat(ergebnis().istSicher()).isFalse();
    }

    @Test
    void geht_die_summe_nicht_auf_werden_alle_stunden_nachgelesen() {
        // 9:30 wurde sicher gelesen und ergibt eine gültige Pause (0) – nur die Summe verrät den Fehler
        woerter = plan("09:30", 95);
        lesungen.put(900, List.of("09:00", "09:00", "09:00", "09:30"));
        auswertung().bearbeite(id.wert());

        assertThat(ergebnis().zeile(LocalDate.of(2026, 12, 8)).stundenMin()).isEqualTo(540);
        assertThat(ergebnis().istSicher()).isTrue();
    }

    @Test
    void laesst_sich_der_summenfehler_nicht_finden_werden_die_stunden_zum_pruefen_markiert() {
        woerter = plan("09:30", 95);
        lesungen.put(900, List.of("09:30", "09:30", "09:30"));
        auswertung().bearbeite(id.wert());

        assertThat(ergebnis().istSicher()).isFalse();
        assertThat(ergebnis().zeilen()).allSatisfy(z -> assertThat(z.unsicher()).contains(Feld.STUNDEN));
    }

    @Test
    void erneute_auswertung_behaelt_korrekturen_von_hand() {
        woerter = plan("09:00", 95);
        var auswertung = auswertung();
        auswertung.bearbeite(id.wert());
        gespeichert.put(id, ergebnis().korrigieren(LocalDate.of(2026, 12, 4),
                new Korrektur("Nachtschicht 1", "19:00", "06:30", "10:30", "getauscht mit Kollege")));

        auswertung.bearbeite(id.wert());

        var zeile = ergebnis().zeile(LocalDate.of(2026, 12, 4));
        assertThat(zeile.korrigiert()).isTrue();
        assertThat(zeile.bemerkung()).isEqualTo("getauscht mit Kollege");
    }

    @Test
    void person_wird_ueber_den_namen_im_kopf_gefunden() {
        assertThat(DienstplanAuswertung.personZumNamen("Mustermann, Daniel",
                List.of(new PersonAnsicht(daniel, "Daniel Mustermann", false), new PersonAnsicht(PersonId.neu(), "Haushalt", true))))
                .contains(daniel);
        assertThat(DienstplanAuswertung.personZumNamen("Müller, Hans", List.of(new PersonAnsicht(daniel, "Daniel Mustermann", false))))
                .isEmpty();
        assertThat(DienstplanAuswertung.anzeigename("Mustermann, Daniel")).isEqualTo("Daniel Mustermann");
    }
}
