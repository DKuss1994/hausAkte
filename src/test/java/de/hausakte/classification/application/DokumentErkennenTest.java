package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.classification.domain.ErkennungTest;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.profile.Dokumentart;
import org.junit.jupiter.api.BeforeEach;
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

class DokumentErkennenTest {

    record Einsortiert(DokumentId id, String art, String ziel, Set<PersonId> personen, PersonId haupt, LocalDate datum) {
    }

    final PersonId daniel = PersonId.neu(), mia = PersonId.neu(), haushalt = PersonId.neu();
    final List<Einsortiert> einsortiert = new ArrayList<>();
    final List<DokumentId> kannWeg = new ArrayList<>();
    final Map<DokumentId, String> status = new HashMap<>();
    final List<Klaerung> klaerungen = new ArrayList<>();
    final Map<PersonId, List<String>> nummern = new HashMap<>();
    final List<Lernbeispiel> beispiele = new ArrayList<>();
    final DokumentId id = DokumentId.neu();
    final Map<DokumentId, String> texte = new HashMap<>();
    final List<DokumentId> eingereiht = new ArrayList<>();
    String text;

    DokumentErkennen erkennen;

    @BeforeEach
    void vorbereiten() {
        Map<String, Dokumentart> arten = new HashMap<>();
        ErkennungTest.ARTEN.forEach(a -> arten.put(a.schluessel(), a));
        var ports = new ErkennungsPorts(
                gesucht -> Optional.of(new DokumentDetail(gesucht, "foto", "fertig", Instant.parse("2026-12-15T08:00:00Z"), "daniel",
                        Set.of(), List.of(), texte.getOrDefault(gesucht, text), null, null, List.of(), 90.0, null)),
                () -> ErkennungTest.ARTEN,
                () -> List.of(new PersonAnsicht(daniel, "Daniel Mustermann", false), new PersonAnsicht(mia, "Mia Mustermann", false),
                        new PersonAnsicht(haushalt, "Haushalt", true)),
                new de.hausakte.archive.Einsortierung() {
                    @Override public void einsortieren(DokumentId d, String art, String ziel, Set<PersonId> p, PersonId h, String n, LocalDate datum) {
                        einsortiert.add(new Einsortiert(d, art, ziel, p, h, datum));
                    }
                    @Override public void alsKannWeg(DokumentId d, String art) { kannWeg.add(d); }
                },
                (d, s) -> status.put(d, s),
                new KlaerungRepository() {
                    @Override public void speichern(Klaerung k) { klaerungen.removeIf(x -> x.id().equals(k.id())); klaerungen.add(k); }
                    @Override public Optional<Klaerung> finde(java.util.UUID kid) { return klaerungen.stream().filter(k -> k.id().equals(kid)).findFirst(); }
                    @Override public List<Klaerung> offene() { return klaerungen.stream().filter(k -> k.antwort() == null).toList(); }
                    @Override public Optional<Klaerung> offeneFuer(DokumentId d) { return offene().stream().filter(k -> k.dokument().equals(d)).findFirst(); }
                },
                new Gedaechtnis() {
                    @Override public Map<PersonId, List<String>> nummern() { return nummern; }
                    @Override public void nummerMerken(PersonId p, String n) { nummern.computeIfAbsent(p, x -> new ArrayList<>()).add(n); }
                    @Override public void beispielMerken(Lernbeispiel b) { beispiele.add(b); }
                    @Override public List<Lernbeispiel> beispiele() { return beispiele; }
                }, null, eingereiht::add);
        erkennen = new DokumentErkennen(ports);
        this.ports = ports;
    }

    ErkennungsPorts ports;
    final List<String> modellGefragt = new ArrayList<>();

    DokumentErkennen mitModell(Sprachmodell modell) {
        return new DokumentErkennen(new ErkennungsPorts(ports.dokumente(), ports.arten(), ports.personen(), ports.einsortierung(),
                ports.status(), ports.klaerungen(), ports.gedaechtnis(), modell, ports.neuPruefen()));
    }

    Sprachmodell antwortet(String art, double sicherheit) {
        return (text, arten, beispiele) -> {
            modellGefragt.add(text);
            return Optional.of(new Sprachmodell.Vorschlag(art, sicherheit, "weil es so aussieht"));
        };
    }

    @Test
    void sprachmodell_bestaetigt_eine_unsichere_vermutung() {
        text = "Gesamtbrutto Herr Daniel Mustermann"; // ein Stichwort: allein zu unsicher
        mitModell(antwortet("gehaltsabrechnung", 0.9)).bearbeite(id.wert());

        assertThat(einsortiert).singleElement().satisfies(e -> assertThat(e.art()).isEqualTo("gehaltsabrechnung"));
        assertThat(status).containsEntry(id, "BITTE_BESTAETIGEN");
    }

    @Test
    void sprachmodell_allein_sortiert_nie_automatisch() {
        text = "Sehr geehrter Herr Daniel Mustermann, anbei Ihre Police für das neue Jahr"; // „Police“: 1 Stichwort Versicherung
        mitModell(antwortet("versicherung", 1.0)).bearbeite(id.wert());
        assertThat(status.get(id)).isNotEqualTo("FERTIG");
    }

    @Test
    void sprachmodell_hebt_eine_knappe_vermutung_nicht_bis_automatisch() {
        text = "Gesamtbrutto Nettoverdienst Herr Daniel Mustermann"; // zwei Stichwörter: knapp unter „automatisch“
        mitModell(antwortet("gehaltsabrechnung", 1.0)).bearbeite(id.wert());

        assertThat(modellGefragt).hasSize(1);
        assertThat(einsortiert).singleElement().satisfies(e -> assertThat(e.art()).isEqualTo("gehaltsabrechnung"));
        assertThat(status).containsEntry(id, "BITTE_BESTAETIGEN");
    }

    @Test
    void sicher_erkannte_dokumente_brauchen_das_sprachmodell_nicht() {
        text = "Lohn- und Gehaltsabrechnung Herr Daniel Mustermann Nettoverdienst Gesamtbrutto";
        mitModell(antwortet("werbung", 1.0)).bearbeite(id.wert());
        assertThat(modellGefragt).isEmpty();
        assertThat(einsortiert.getFirst().art()).isEqualTo("gehaltsabrechnung");
    }

    @Test
    void erfundene_dokumentart_des_modells_wird_ignoriert() {
        text = "Gesamtbrutto Herr Daniel Mustermann";
        mitModell(antwortet("steuerbescheid-2026", 1.0)).bearbeite(id.wert());
        assertThat(status).containsEntry(id, "KLAERUNG_NOETIG");
    }

    @Test
    void ohne_erreichbares_sprachmodell_geht_es_ohne_weiter() {
        text = "Gesamtbrutto Herr Daniel Mustermann";
        mitModell((t, a, b) -> { throw new Sprachmodell.NichtErreichbar("Verbindung abgelehnt"); }).bearbeite(id.wert());
        assertThat(status).containsEntry(id, "KLAERUNG_NOETIG");
        assertThat(klaerungen.getFirst().gruende()).anyMatch(g -> g.contains("Sprachmodell nicht erreichbar"));
    }

    @Test
    void sicher_erkanntes_dokument_wird_mit_datum_einsortiert() {
        text = "Lohn- und Gehaltsabrechnung 12.2025 Herr Daniel Mustermann Nettoverdienst Gesamtbrutto";
        erkennen.bearbeite(id.wert());

        assertThat(einsortiert).singleElement().satisfies(e -> {
            assertThat(e.art()).isEqualTo("gehaltsabrechnung");
            assertThat(e.ziel()).isEqualTo("{person}/Arbeit/Gehalt");
            assertThat(e.haupt()).isEqualTo(daniel);
            assertThat(e.datum()).isEqualTo(LocalDate.of(2025, 12, 31));
        });
        assertThat(status).containsEntry(id, "FERTIG");
        assertThat(klaerungen).isEmpty();
    }

    @Test
    void unsicheres_dokument_landet_in_der_klaerungs_inbox() {
        text = "Lohn- und Gehaltsabrechnung Mustermann, Musterweg 1 Nettoverdienst Gesamtbrutto";
        erkennen.bearbeite(id.wert());

        assertThat(einsortiert).isEmpty();
        assertThat(status).containsEntry(id, "KLAERUNG_NOETIG");
        assertThat(klaerungen).singleElement().satisfies(k -> {
            assertThat(k.frage()).isEqualTo("Wem gehört das? (Gehaltsabrechnung)");
            assertThat(k.vorschlaege()).extracting("text").contains("Daniel Mustermann", "Mia Mustermann");
        });
    }

    @Test
    void schon_eingeordnete_dokumente_werden_nicht_ueberschrieben() {
        text = "Lohn- und Gehaltsabrechnung Herr Daniel Mustermann Nettoverdienst Gesamtbrutto";
        var eingeordnet = new DokumentDetail(id, "foto", "fertig", Instant.now(), "daniel", Set.of(), List.of(), text, null, null,
                List.of(), 90.0, null, "versicherung", de.hausakte.archive.OrdnerId.neu(), false);
        erkennen = new DokumentErkennen(new ErkennungsPorts(g -> Optional.of(eingeordnet), () -> ErkennungTest.ARTEN, List::of,
                null, (d, s) -> status.put(d, s), null, null));
        erkennen.bearbeite(id.wert());
        assertThat(einsortiert).isEmpty();
        assertThat(status).containsEntry(id, "FERTIG");
    }

    @Test
    void werbung_wird_als_kann_weg_markiert() {
        text = "Starte jetzt mit 30 € Rabatt! Code HALLO30 Gutschein";
        erkennen.bearbeite(id.wert());
        assertThat(kannWeg).containsExactly(id);
    }

    @Test
    void antwort_sortiert_ein_und_merkt_sich_neue_nummern_der_person() {
        text = "Lohn- und Gehaltsabrechnung Mustermann, Musterweg 1 Pers.-Nr. 777 Versicherungsnr. 12010190M001 Nettoverdienst Gesamtbrutto";
        erkennen.bearbeite(id.wert());
        Klaerung k = klaerungen.getFirst();

        erkennen.beantworten(k.id(), "gehaltsabrechnung", daniel, "daniel");

        assertThat(einsortiert).singleElement().satisfies(e -> assertThat(e.haupt()).isEqualTo(daniel));
        assertThat(status).containsEntry(id, "FERTIG");
        assertThat(klaerungen.getFirst().antwort()).isNotNull();
        assertThat(nummern.get(daniel)).contains("12010190M001");
        assertThat(beispiele).singleElement().satisfies(b -> assertThat(b.art()).isEqualTo("gehaltsabrechnung"));
    }

    @Test
    void gelernte_nummer_erkennt_das_naechste_dokument_automatisch() {
        nummern.put(daniel, new ArrayList<>(List.of("12010190M001")));
        text = "Lohn- und Gehaltsabrechnung Versicherungsnr. 12010190M001 Nettoverdienst Gesamtbrutto";
        erkennen.bearbeite(id.wert());
        assertThat(einsortiert).singleElement().satisfies(e -> assertThat(e.haupt()).isEqualTo(daniel));
    }

    @Test
    void bestaetigte_beispiele_helfen_bei_aehnlichen_dokumenten() {
        beispiele.add(new Lernbeispiel("sonstiges-test", "vereinsbeitrag", "Sportverein Musterdorf e.V. Mitgliedsbeitrag Jahresbeitrag Abbuchung Vereinsheim"));
        text = "Sportverein Musterdorf e.V. Jahresbeitrag 2027 Abbuchung Vereinsheim Herr Daniel Mustermann";
        var aehnlich = AusBeispielenLernen.nachbarn(text, beispiele);
        assertThat(aehnlich).isNotEmpty();
        assertThat(aehnlich.getFirst().beispiel().art()).isEqualTo("vereinsbeitrag");
    }

    @Test
    void mittlere_sicherheit_wird_eingeordnet_aber_zum_bestaetigen_markiert() {
        text = "Gesamtbrutto Nettoverdienst Herr Daniel Mustermann"; // zwei Stichwörter: ca. 74 %
        erkennen.bearbeite(id.wert());
        assertThat(einsortiert).hasSize(1);
        assertThat(status).containsEntry(id, "BITTE_BESTAETIGEN");
    }

    // ------------------------------------------------------------------------------------- nach einer Antwort neu prüfen

    // Testfall 8
    @Test
    void antwort_laesst_offene_fragen_neu_pruefen_und_was_jetzt_sicher_ist_wird_einsortiert() {
        var zweiter = DokumentId.neu();
        texte.put(id, "Mitteilung zum Beitrag 2027 www.provinzial-x.de Hausrat");
        texte.put(zweiter, "Hinweis zur Police, Rückfragen www.provinzial-x.de");
        erkennen.bearbeite(id.wert());
        erkennen.bearbeite(zweiter.wert());
        assertThat(klaerungen).hasSize(2);

        erkennen.beantworten(klaerungen.getFirst().id(), "versicherung", null, "daniel");
        assertThat(eingereiht).containsExactly(zweiter);

        erkennen.bearbeite(zweiter.wert());
        assertThat(einsortiert).extracting(Einsortiert::id).contains(zweiter);
        assertThat(status.get(zweiter)).isIn("FERTIG", "BITTE_BESTAETIGEN");
        assertThat(klaerungen.stream().filter(k -> k.dokument().equals(zweiter))).singleElement()
                .satisfies(k -> assertThat(k.antwort().von()).isEqualTo(DokumentErkennen.NEU_GELERNT));
        assertThat(beispiele).extracting(Lernbeispiel::quelle).doesNotContain(zweiter.toString()); // nie aus eigenen Vermutungen lernen
    }

    // Testfall 9
    @Test
    void erneute_pruefung_ohne_neues_wissen_laesst_die_frage_stehen() {
        text = "Ein Schreiben ohne Stichwörter";
        erkennen.bearbeite(id.wert());
        erkennen.bearbeite(id.wert());
        assertThat(klaerungen).singleElement().satisfies(k -> assertThat(k.antwort()).isNull());
        assertThat(status).containsEntry(id, "KLAERUNG_NOETIG");
    }

    @Test
    void stapel_fragen_werden_nicht_neu_erkannt() {
        var foto = DokumentId.neu();
        klaerungen.add(new Klaerung(java.util.UUID.randomUUID(), foto, "Gehört dieses Foto zum Foto davor?",
                List.of(new de.hausakte.classification.domain.Vorschlag(StapelPruefen.GETRENNT, null, "Nein")), List.of(), null, Instant.now()));
        text = "Lohn- und Gehaltsabrechnung Mustermann, Musterweg 1 Nettoverdienst Gesamtbrutto";
        erkennen.bearbeite(id.wert());
        erkennen.beantworten(klaerungen.getLast().id(), "gehaltsabrechnung", daniel, "daniel");
        assertThat(eingereiht).doesNotContain(foto);
    }
}
