package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;
import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

public class ErkennungTest {

    public static final List<Dokumentart> ARTEN = List.of(
            new Dokumentart("dienstplan", "Dienstplan", List.of("Dienstplanauskunft", "Dienstplan"), List.of(), "{person}/Arbeit", false, null),
            new Dokumentart("gehaltsabrechnung", "Gehaltsabrechnung", List.of("Lohn- und Gehaltsabrechnung", "Nettoverdienst", "Gesamtbrutto"),
                    List.of("Lohnsteuerbescheinigung"), "{person}/Arbeit/Gehalt", false, null),
            new Dokumentart("lohnsteuerbescheinigung", "Lohnsteuerbescheinigung", List.of("Lohnsteuerbescheinigung"), List.of(), "{person}/Steuern", false, null),
            new Dokumentart("arbeitsagentur", "Arbeitsagentur", List.of("Bundesagentur für Arbeit", "Vermittlungsvorschlag"), List.of(), "{person}/Behörden", false, null),
            new Dokumentart("versicherung", "Versicherung", List.of("Versicherungsschein", "Police"), List.of(), "Haushalt/Versicherungen", false, "Haushalt"),
            new Dokumentart("werbung", "Werbung", List.of("Rabatt", "Gutschein", "Code"), List.of(), null, true, null),
            new Dokumentart("sonstiges", "Sonstiges", List.of(), List.of(), "{person}/Sonstiges", false, null));

    final PersonId daniel = PersonId.neu(), mia = PersonId.neu(), emil = PersonId.neu(), haushalt = PersonId.neu();
    final List<PersonMerkmale> personen = List.of(
            new PersonMerkmale(daniel, "Daniel Mustermann", false, List.of("123D456789", "777")),
            new PersonMerkmale(mia, "Mia Mustermann", false, List.of()),
            new PersonMerkmale(emil, "Emil Mustermann", false, List.of()),
            new PersonMerkmale(haushalt, "Haushalt", true, List.of()));

    // ------------------------------------------------------------------------------------------------- Dokumentart

    @Test
    void eindeutige_stichwoerter_ergeben_hohe_konfidenz() {
        var art = ArtErkennung.bewerte("Lohn- und Gehaltsabrechnung 02.2026 GESAMTBRUTTO 2.384,34 NETTOVERDIENST 1.757,07", ARTEN);
        assertThat(art.beste().art()).isEqualTo("gehaltsabrechnung");
        assertThat(art.konfidenz().wert()).isGreaterThanOrEqualTo(0.85);
        assertThat(art.beste().gruende()).anyMatch(g -> g.contains("Nettoverdienst"));
    }

    @Test
    void ocr_tippfehler_in_langen_stichwoertern_werden_toleriert() {
        var art = ArtErkennung.bewerte("Dienstplanauskunlt für Mustermann, Daniel [999]", ARTEN);
        assertThat(art.beste().art()).isEqualTo("dienstplan");
    }

    @Test
    void ausschlusswort_spricht_gegen_eine_art() {
        var art = ArtErkennung.bewerte("Ausdruck der elektronischen Lohnsteuerbescheinigung für 2025 Gesamtbrutto", ARTEN);
        assertThat(art.beste().art()).isEqualTo("lohnsteuerbescheinigung");
    }

    @Test
    void kurze_stichwoerter_zaehlen_nur_als_ganzes_wort() {
        var art = ArtErkennung.bewerte("Barcode Postcodex Geschäftsbrief", ARTEN);
        assertThat(art.konfidenz().wert()).isLessThan(0.6);
    }

    @Test
    void ohne_treffer_ist_die_konfidenz_null_und_sonstiges_vorne() {
        var art = ArtErkennung.bewerte("Liebe Grüße aus dem Urlaub", ARTEN);
        assertThat(art.konfidenz().wert()).isZero();
        assertThat(art.beste().art()).isEqualTo("sonstiges");
    }

    @Test
    void zwei_gleich_starke_arten_ergeben_niedrige_konfidenz() {
        var art = ArtErkennung.bewerte("Police Rabatt", ARTEN);
        assertThat(art.konfidenz().stufe()).isEqualTo(Konfidenz.Stufe.KLAEREN);
        assertThat(art.kandidaten()).extracting(ArtKandidat::art).startsWith("versicherung", "werbung");
    }

    // ---------------------------------------------------------------------------------------------------- Person

    @Test
    void voller_name_in_beiden_schreibweisen() {
        assertThat(PersonErkennung.erkenne("Herr Daniel Mustermann Musterweg 1", personen).beste().person()).isEqualTo(daniel);
        assertThat(PersonErkennung.erkenne("Dienstplanauskunft für Mustermann, Daniel", personen).beste().person()).isEqualTo(daniel);
        assertThat(PersonErkennung.erkenne("Herr Daniel Mustermann", personen).konfidenz().wert()).isGreaterThanOrEqualTo(0.85);
    }

    @Test
    void nur_der_familienname_reicht_nicht() {
        var p = PersonErkennung.erkenne("Mustermann, Musterweg 1", personen);
        assertThat(p.konfidenz().stufe()).isEqualTo(Konfidenz.Stufe.KLAEREN);
    }

    // Testfall 6
    @Test
    void familie_oder_eheleute_gehoert_zum_haushalt_zum_bestaetigen() {
        for (String anschrift : List.of("Familie Mustermann, Musterweg 1", "Eheleute Daniel und Mia Mustermann", "Herrn und Frau Familie . Mustermann")) {
            var p = PersonErkennung.erkenne(anschrift, personen);
            assertThat(p.beste().person()).as(anschrift).isEqualTo(haushalt);
            assertThat(p.konfidenz().stufe()).as(anschrift).isEqualTo(Konfidenz.Stufe.BESTAETIGEN);
        }
    }

    // Testfall 5
    @Test
    void wer_im_anschriftfeld_steht_zaehlt_mehr_als_eine_erwaehnung() {
        var p = PersonErkennung.erkenne("Herrn . Daniel Mustermann Musterweg 1 12345 Musterstadt  Betreff: Ihr Sohn Emil Mustermann, geb. 2021", personen);
        assertThat(p.beste().person()).isEqualTo(daniel);
        assertThat(p.konfidenz().stufe()).isNotEqualTo(Konfidenz.Stufe.KLAEREN);
        assertThat(p.beste().gruende()).anyMatch(g -> g.contains("Anschrift"));
    }

    @Test
    void zusatzpunkte_fuer_eine_person_auch_wenn_sie_im_text_fehlt() {
        var p = PersonErkennung.plus(PersonErkennung.erkenne("Verdienstabrechnung Mia Gabler", personen), mia, 3, "wie bei bestätigten");
        assertThat(p.beste().person()).isEqualTo(mia);
        assertThat(p.konfidenz().wert()).isGreaterThanOrEqualTo(Konfidenz.AUTOMATISCH);
    }

    @Test
    void bekannte_nummer_erkennt_die_person_auch_mit_ocr_verwechslungen() {
        // „D“ als „0“ gelesen
        var p = PersonErkennung.erkenne("Kundennummer 1230456789", personen);
        assertThat(p.beste().person()).isEqualTo(daniel);
        assertThat(p.beste().gruende()).anyMatch(g -> g.contains("123D456789"));
    }

    @Test
    void kurze_nummern_zaehlen_nur_als_ganzes_wort() {
        assertThat(PersonErkennung.erkenne("Betrag 1430,00", personen).konfidenz().wert()).isZero();
    }

    @Test
    void haushalt_wird_nie_ueber_den_namen_erkannt() {
        assertThat(PersonErkennung.erkenne("Haushalt", personen).konfidenz().wert()).isZero();
    }

    // ------------------------------------------------------------------------------------------------ Datum

    @Test
    void dokumentdatum_aus_beschriftung_ort_oder_abrechnungsmonat() {
        var erfasst = LocalDate.of(2026, 12, 15);
        assertThat(Dokumentdatum.finde("Mein Zeichen 123 Datum 26 03 2026 Seite", erfasst)).contains(LocalDate.of(2026, 3, 26));
        assertThat(Dokumentdatum.finde("Münster, 08.04.2026 Starte jetzt", erfasst)).contains(LocalDate.of(2026, 4, 8));
        assertThat(Dokumentdatum.finde("Lohn- und Gehaltsabrechnung 12.2025 Geburtsdatum 01.01.1990", erfasst))
                .contains(LocalDate.of(2025, 12, 31));
        assertThat(Dokumentdatum.finde("Dienstplanauskunft 01.12.2026 - 31.12.2026", erfasst)).contains(LocalDate.of(2026, 12, 1));
    }

    @Test
    void geburtsdaten_und_unplausible_jahre_sind_kein_dokumentdatum() {
        var erfasst = LocalDate.of(2026, 12, 15);
        assertThat(Dokumentdatum.finde("Geburtsdatum 01.01.1990 Eintritt", erfasst)).isEmpty();
        assertThat(Dokumentdatum.finde("Ablauf 01.01.2099", erfasst)).isEmpty();
        assertThat(Dokumentdatum.finde("Brief vom 03.11.2026 wegen", erfasst)).contains(LocalDate.of(2026, 11, 3));
    }

    // ------------------------------------------------------------------------------------------------ Entscheidung

    @Test
    void sichere_art_und_person_werden_automatisch_einsortiert() {
        var e = Erkennung.entscheide(
                ArtErkennung.bewerte("Lohn- und Gehaltsabrechnung Nettoverdienst Gesamtbrutto", ARTEN),
                PersonErkennung.erkenne("Herr Daniel Mustermann", personen), ARTEN, personen);
        assertThat(e.stufe()).isEqualTo(Konfidenz.Stufe.AUTOMATISCH);
        assertThat(e.art()).isEqualTo("gehaltsabrechnung");
        assertThat(e.hauptperson()).isEqualTo(daniel);
    }

    @Test
    void unsichere_person_fuehrt_zur_frage_mit_vorschlaegen() {
        var e = Erkennung.entscheide(
                ArtErkennung.bewerte("Lohn- und Gehaltsabrechnung Nettoverdienst Gesamtbrutto", ARTEN),
                PersonErkennung.erkenne("Mustermann, Musterweg 1", personen), ARTEN, personen);
        assertThat(e.stufe()).isEqualTo(Konfidenz.Stufe.KLAEREN);
        assertThat(e.frage()).isEqualTo("Wem gehört das? (Gehaltsabrechnung)");
    }

    @Test
    void unsichere_art_fragt_nach_den_besten_vermutungen() {
        var e = Erkennung.entscheide(ArtErkennung.bewerte("Police Rabatt", ARTEN),
                PersonErkennung.erkenne("Daniel Mustermann", personen), ARTEN, personen);
        assertThat(e.stufe()).isEqualTo(Konfidenz.Stufe.KLAEREN);
        assertThat(e.frage()).isEqualTo("Was ist das: Versicherung oder Werbung?");
        assertThat(e.vorschlaege()).extracting(Vorschlag::art).containsExactly("versicherung", "werbung");
    }

    @Test
    void haushaltsart_nimmt_den_haushalt_auch_ohne_erkannte_person() {
        var e = Erkennung.entscheide(ArtErkennung.bewerte("Versicherungsschein Police Nr. 4711", ARTEN),
                PersonErkennung.erkenne("Sehr geehrte Damen und Herren", personen), ARTEN, personen);
        assertThat(e.stufe()).isEqualTo(Konfidenz.Stufe.AUTOMATISCH);
        assertThat(e.hauptperson()).isEqualTo(haushalt);
    }

    @Test
    void werbung_braucht_keine_person() {
        var e = Erkennung.entscheide(ArtErkennung.bewerte("30 € Rabatt mit dem Code HALLO30, Gutschein", ARTEN),
                PersonErkennung.erkenne("Hallo an alle", personen), ARTEN, personen);
        assertThat(e.art()).isEqualTo("werbung");
        assertThat(e.stufe()).isNotEqualTo(Konfidenz.Stufe.KLAEREN);
    }

    @Test
    void konfidenz_stufen() {
        assertThat(new Konfidenz(0.9).stufe()).isEqualTo(Konfidenz.Stufe.AUTOMATISCH);
        assertThat(new Konfidenz(0.7).stufe()).isEqualTo(Konfidenz.Stufe.BESTAETIGEN);
        assertThat(new Konfidenz(0.3).stufe()).isEqualTo(Konfidenz.Stufe.KLAEREN);
        assertThat(Optional.of(new Konfidenz(0.5)).map(Konfidenz::prozent)).contains("50 %");
    }

    @Test
    void frage_bei_nur_einer_oder_gar_keiner_vermutung() {
        var eine = Erkennung.entscheide(ArtErkennung.bewerte("Police", ARTEN), PersonErkennung.erkenne("Daniel Mustermann", personen), ARTEN, personen);
        assertThat(eine.frage()).isEqualTo("Ist das: Versicherung?");
        var keine = Erkennung.entscheide(ArtErkennung.bewerte("Hallo", ARTEN), PersonErkennung.erkenne("Daniel Mustermann", personen), ARTEN, personen);
        assertThat(keine.frage()).isEqualTo("Was ist das für ein Dokument?");
        assertThat(keine.vorschlaege()).isEmpty();
    }

    @Test
    void zusatzpunkte_aus_aehnlichkeit_heben_eine_art_nach_vorne() {
        var art = ArtErkennung.bewerte("Police Rabatt", ARTEN);
        var gestaerkt = ArtErkennung.plus(art, "werbung", 2, "ähnlich");
        assertThat(gestaerkt.beste().art()).isEqualTo("werbung");
        assertThat(gestaerkt.beste().gruende()).contains("ähnlich");
        assertThat(gestaerkt.konfidenz().wert()).isGreaterThan(art.konfidenz().wert());
        assertThat(ArtErkennung.plus(art, "gibtsnicht", 5, "x")).isSameAs(art);
    }

    @Test
    void unmoegliche_monate_und_konfidenzen_werden_abgelehnt() {
        assertThat(Dokumentdatum.finde("Lohn- und Gehaltsabrechnung 13.2025", LocalDate.of(2026, 1, 5))).isEmpty();
        assertThat(Dokumentdatum.finde(null, LocalDate.of(2026, 1, 5))).isEmpty();
        assertThat(Dokumentdatum.finde("Datum 31.02.2026", LocalDate.of(2026, 3, 1))).isEmpty();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new Konfidenz(1.5)).isInstanceOf(IllegalArgumentException.class);
        assertThat(PersonErkennung.ocrNormal("12010190M001")).isEqualTo("12010190M001".replace('B', '8'));
    }

    @Test
    void erkannte_person_wird_bei_haushaltsdokumenten_zusaetzlich_zugeordnet() {
        var e = Erkennung.entscheide(ArtErkennung.bewerte("Versicherungsschein Police", ARTEN),
                PersonErkennung.erkenne("Herr Daniel Mustermann", personen), ARTEN, personen);
        assertThat(e.hauptperson()).isEqualTo(haushalt);
        assertThat(e.personen()).containsExactlyInAnyOrder(haushalt, daniel);
    }
}
