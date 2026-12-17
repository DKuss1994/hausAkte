package de.hausakte.classification.application;

import de.hausakte.classification.domain.ArtErgebnis;
import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.classification.domain.PersonErkennung;
import de.hausakte.classification.domain.PersonMerkmale;
import de.hausakte.identity.PersonId;
import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AusBeispielenLernenTest {

    static final List<Dokumentart> ARTEN = List.of(
            new Dokumentart("behoerde", "Behördenschreiben", List.of("Bescheid", "Aktenzeichen"), List.of(), "{person}/Behörden", false, null),
            new Dokumentart("finanzamt", "Finanzamt & Steuern", List.of("Steuernummer", "Bescheid"), List.of(), "Haushalt/Steuern", false, null),
            new Dokumentart("rechnung", "Rechnung", List.of("Rechnung"), List.of(), "Haushalt/Rechnungen", false, null),
            new Dokumentart("vertrag", "Vertrag", List.of("Vertrag"), List.of(), "Haushalt/Verträge", false, null),
            new Dokumentart("versicherung", "Versicherung", List.of("Versicherung"), List.of(), "Haushalt/Versicherungen", false, null),
            new Dokumentart("bank", "Bank & Konto", List.of("Konto"), List.of(), "Haushalt/Bank", false, null),
            new Dokumentart("sonstiges", "Sonstiges", List.of(), List.of(), "{person}/Sonstiges", false, null));

    static Lernbeispiel beispiel(String art, String text) {
        return new Lernbeispiel(art + text.hashCode(), art, text);
    }

    static ArtErgebnis erkenne(String text, List<Lernbeispiel> beispiele) {
        return AusBeispielenLernen.art(ArtErkennung.bewerte(text, ARTEN), text, beispiele);
    }

    // Testfall 1
    @Test
    void bekannter_absender_entscheidet_zwischen_gleich_starken_arten() {
        var beispiele = List.of(
                beispiel("finanzamt", "Finanzamt Musterstadt-Außenstadt Einkommensteuer 2023 www.finanzamt.nrw.de Bescheid"),
                beispiel("finanzamt", "Finanzamt Musterstadt-Außenstadt Erläuterungen www.finanzamt.nrw.de Steuernummer"));
        var art = erkenne("Ihr Bescheid über Grundsteuer, Rückfragen unter www.finanzamt.nrw.de, Aktenzeichen 12", beispiele);
        assertThat(art.beste().art()).isEqualTo("finanzamt");
        assertThat(art.beste().gruende()).anyMatch(g -> g.contains("finanzamt.nrw.de"));
    }

    // Testfall 2
    @Test
    void widerspruechlicher_absender_gibt_keinen_bonus() {
        var beispiele = List.of(beispiel("rechnung", "1und1 Rechnung Dezember www.1und1.de"),
                beispiel("vertrag", "1und1 Auftragsbestätigung www.1und1.de"));
        var art = erkenne("Ihre Nachricht von www.1und1.de", beispiele);
        assertThat(art.kandidaten()).allSatisfy(k -> assertThat(k.gruende()).noneMatch(g -> g.contains("Absender")));
    }

    // Testfall 4: die eigene IBAN steht in Briefen ganz verschiedener Absender
    @Test
    void kennzeichen_das_bei_verschiedenen_arten_vorkommt_zaehlt_nicht() {
        String eigene = "IBAN DE12 3456 7890 1234 5678 90";
        var beispiele = List.of(beispiel("rechnung", "Stadtwerke Abschlag Lastschrift von " + eigene),
                beispiel("versicherung", "Beitrag wird abgebucht von " + eigene),
                beispiel("bank", "Kontoauszug " + eigene));
        var art = erkenne("Rechnung, wir buchen ab von " + eigene, beispiele);
        assertThat(art.beste().gruende()).noneMatch(g -> g.contains("Absender"));
    }

    // Echter Fall: die eigene IBAN war nur in zwei bestätigten Bankbriefen – Erstattungen der Krankenversicherung landeten bei „Bank“
    @Test
    void eigene_iban_aus_dem_archiv_zaehlt_nicht_als_absender() {
        String eigene = "IBAN DE12 3456 7890 1234 5678 90";
        var beispiele = List.of(beispiel("bank", "Volksbank neue Bedingungen " + eigene),
                beispiel("bank", "Volksbank Schließfach " + eigene));
        String erstattung = "Krankenversicherung Leistungsabrechnung Zahnvorsorge, wir überweisen auf " + eigene;
        assertThat(erkenne(erstattung, beispiele).kandidaten()).anyMatch(k -> k.gruende().stream().anyMatch(g -> g.contains("Absender")));

        Set<String> allgemein = AusBeispielenLernen.allgemeineKennzeichen(List.of(
                java.util.Map.entry("bank", Set.of("iban:DE12345678901234567890", "web:volksbank.de")),
                java.util.Map.entry("versicherung", Set.of("iban:DE12345678901234567890", "web:ruv.de")),
                java.util.Map.entry("behoerde", Set.of("iban:DE12345678901234567890")),
                java.util.Map.entry("finanzamt", Set.of("iban:DE99000000000000000001")),
                java.util.Map.entry("behoerde", Set.of("iban:DE99000000000000000001"))));
        assertThat(allgemein).containsExactly("iban:DE12345678901234567890"); // Finanzamts-IBAN bei nur 2 Arten bleibt Absender

        var art = erkenne(erstattung, AusBeispielenLernen.ohne(beispiele, allgemein));
        assertThat(art.kandidaten()).allSatisfy(k -> assertThat(k.gruende()).noneMatch(g -> g.contains("Absender")));
    }

    @Test
    void ein_einzelner_bekannter_absender_allein_sortiert_nicht_automatisch_ein() {
        var beispiele = List.of(beispiel("versicherung", "KZVK Dortmund www.kzvk-dortmund.de"));
        var art = erkenne("Mitteilung www.kzvk-dortmund.de", beispiele);
        assertThat(art.beste().art()).isEqualTo("versicherung");
        assertThat(art.konfidenz().wert()).isLessThan(Konfidenz.AUTOMATISCH);
    }

    // Testfall 7
    @Test
    void die_aehnlichsten_beispiele_stimmen_ab() {
        var beispiele = List.of(
                beispiel("versicherung", "Provinzial Hausratversicherung Schadenmeldung Wohnung Wasserschaden Sachschaden Gutachter"),
                beispiel("versicherung", "Provinzial Hausratversicherung Beitragsrechnung Wohnung Sachschaden Gutachter"),
                beispiel("bank", "Provinzial Sparkasse Wohnung Kontoauszug Gutachter Überweisung"));
        var art = erkenne("Provinzial Schadenmeldung Wohnung Sachschaden Gutachter Termin", beispiele);
        assertThat(art.beste().art()).isEqualTo("versicherung");
    }

    @Test
    void seltene_woerter_zaehlen_mehr_als_haeufige() {
        var beispiele = List.of(
                beispiel("vertrag", "Musterstadt Musterweg Herrn Daniel Telefon Datum Seite Sonnenschein Betreuungsvertrag"),
                beispiel("rechnung", "Musterstadt Musterweg Herrn Daniel Telefon Datum Seite Stadtwerke Abschlag"),
                beispiel("rechnung", "Musterstadt Musterweg Herrn Daniel Telefon Datum Seite Telekom Mobilfunk"));
        var art = erkenne("Musterstadt Musterweg Herrn Daniel Telefon Datum Sonnenschein Elternbeitrag", beispiele);
        assertThat(art.beste().art()).isEqualTo("vertrag");
    }

    @Test
    void ohne_aehnliche_beispiele_bleibt_alles_wie_es_ist() {
        var regeln = ArtErkennung.bewerte("Rechnung Nr. 4711", ARTEN);
        var art = AusBeispielenLernen.art(regeln, "Rechnung Nr. 4711", List.of(beispiel("bank", "Kontoauszug Volksbank Saldo")));
        assertThat(art).isEqualTo(regeln);
    }

    @Test
    void absender_wird_aus_dem_volltext_gemerkt() {
        var b = new Lernbeispiel("q", "kita-schule", "Kurzer Ausschnitt", null, Set.of("web:sonnenschein-musterstadt.de"));
        assertThat(b.absender()).containsExactly("web:sonnenschein-musterstadt.de");
        assertThat(beispiel("x", "www.kzvk-dortmund.de").absender()).containsExactly("web:kzvk-dortmund.de");
    }

    // ------------------------------------------------------------------------------------------------ Person

    static final PersonId DANIEL = PersonId.neu(), MIA = PersonId.neu();
    static final List<PersonMerkmale> PERSONEN = List.of(new PersonMerkmale(DANIEL, "Daniel Mustermann", false, List.of()),
            new PersonMerkmale(MIA, "Mia Mustermann", false, List.of()));

    static Lernbeispiel beispiel(String art, PersonId person, String text) {
        return Lernbeispiel.aus(art + text.hashCode(), art, text, person);
    }

    @Test
    void person_aus_aehnlichen_bestaetigten_dokumenten() {
        var beispiele = List.of(
                beispiel("gehaltsabrechnung", MIA, "Volksbank Verdienstabrechnung Nachbarstadt Hauptstr Mia Gabler Steuerklasse"),
                beispiel("gehaltsabrechnung", MIA, "Volksbank Verdienstabrechnung Nachbarstadt Hauptstr Gabler Urlaub Steuerklasse"));
        String text = "Volksbank Verdienstabrechnung Nachbarstadt Hauptstr Gabler Steuerklasse Oktober";
        var person = AusBeispielenLernen.person(PersonErkennung.erkenne(text, PERSONEN), text, beispiele);
        assertThat(person.beste().person()).isEqualTo(MIA);
        assertThat(person.konfidenz().wert()).isGreaterThanOrEqualTo(Konfidenz.BESTAETIGEN);
    }

    @Test
    void uneinige_beispiele_sagen_nichts_ueber_die_person() {
        var beispiele = List.of(beispiel("gesundheit", MIA, "Praxis Dr. Hartog Termin Impfung Kinderarzt"),
                beispiel("gesundheit", DANIEL, "Praxis Dr. Hartog Termin Impfung Kinderarzt"));
        String text = "Praxis Dr. Hartog Termin Impfung Kinderarzt";
        var regeln = PersonErkennung.erkenne(text, PERSONEN);
        assertThat(AusBeispielenLernen.person(regeln, text, beispiele)).isEqualTo(regeln);
    }

    @Test
    void bekannter_absender_mit_immer_derselben_person() {
        var beispiele = List.of(beispiel("versicherung", DANIEL, "Schreiben www.kzvk-dortmund.de Versicherungsverlauf"),
                beispiel("versicherung", DANIEL, "Rentenauskunft www.kzvk-dortmund.de"));
        String text = "Mitteilung zur Zusatzrente www.kzvk-dortmund.de";
        var person = AusBeispielenLernen.person(PersonErkennung.erkenne(text, PERSONEN), text, beispiele);
        assertThat(person.beste().person()).isEqualTo(DANIEL);
        assertThat(person.beste().gruende()).anyMatch(g -> g.contains("kzvk-dortmund.de"));
    }
}
