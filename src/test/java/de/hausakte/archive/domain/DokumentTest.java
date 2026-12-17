package de.hausakte.archive.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.identity.PersonId;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DokumentTest {

    static Original original() {
        return new Original(1, "dienstplan.jpg", Dateiformat.JPG, 1234, Pruefsumme.von(new byte[]{1}),
                "originals/2026/12/x.jpg");
    }

    @Test
    void neues_dokument_wartet_auf_verarbeitung() {
        var dokument = Dokument.erfasst(DokumentId.neu(), "Dienstplan Dezember", Set.of(), Instant.EPOCH, "daniel",
                List.of(original()));
        assertThat(dokument.status()).isEqualTo(Status.WARTET);
        assertThat(dokument.status().anzeige()).isEqualTo("wartet");
    }

    @Test
    void leerer_titel_bekommt_platzhalter() {
        var dokument = Dokument.erfasst(DokumentId.neu(), "  ", Set.of(), Instant.EPOCH, "daniel", List.of(original()));
        assertThat(dokument.titel()).isEqualTo("Unbenanntes Dokument");
    }

    @Test
    void dokument_braucht_mindestens_ein_original() {
        assertThatThrownBy(() -> Dokument.erfasst(DokumentId.neu(), "x", Set.of(), Instant.EPOCH, "daniel", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void personen_sind_unveraenderlich() {
        var person = PersonId.neu();
        var dokument = Dokument.erfasst(DokumentId.neu(), "x", Set.of(person), Instant.EPOCH, "daniel", List.of(original()));
        assertThat(dokument.personen()).containsExactly(person);
        assertThatThrownBy(() -> dokument.personen().add(PersonId.neu())).isInstanceOf(UnsupportedOperationException.class);
    }

    Dokument neu() {
        return Dokument.erfasst(DokumentId.neu(), "x", Set.of(), Instant.EPOCH, "daniel", List.of(original()));
    }

    @Test
    void verarbeitung_laeuft_und_wird_mit_ergebnis_abgeschlossen() {
        var ergebnis = new Verarbeitung("Dienstplan Dezember", "pdf/x.pdf", "thumbs/x.jpg", List.of("Das Foto ist zu dunkel."), 87.5, null);
        var fertig = neu().verarbeitungBeginnen().verarbeitungAbschliessen(ergebnis);
        assertThat(fertig.status()).isEqualTo(Status.FERTIG);
        assertThat(fertig.verarbeitung()).isEqualTo(ergebnis);
    }

    @Test
    void fehlschlag_merkt_sich_den_grund() {
        var d = neu().verarbeitungBeginnen().verarbeitungFehlgeschlagen("Tesseract abgestürzt");
        assertThat(d.status()).isEqualTo(Status.FEHLER);
        assertThat(d.verarbeitung().fehlergrund()).isEqualTo("Tesseract abgestürzt");
    }

    @Test
    void fertige_oder_fehlgeschlagene_dokumente_koennen_neu_verarbeitet_werden() {
        var fehler = neu().verarbeitungBeginnen().verarbeitungFehlgeschlagen("x").neuVerarbeiten();
        assertThat(fehler.status()).isEqualTo(Status.WARTET);
        assertThat(fehler.verarbeitung().fehlergrund()).isNull();
        var fertig = neu().verarbeitungBeginnen().verarbeitungAbschliessen(Verarbeitung.LEER).neuVerarbeiten();
        assertThat(fertig.status()).isEqualTo(Status.WARTET);
    }

    @Test
    void ein_laufendes_dokument_kann_nicht_neu_gestartet_werden() {
        assertThatThrownBy(() -> neu().verarbeitungBeginnen().neuVerarbeiten()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void abschliessen_geht_nur_waehrend_der_verarbeitung() {
        assertThatThrownBy(() -> neu().verarbeitungAbschliessen(Verarbeitung.LEER)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ein_wartendes_dokument_darf_nach_absturz_erneut_beginnen() {
        // Nach einem Neustart setzt die Warteschlange unterbrochene Jobs zurück; das Dokument steht dann noch auf LAEUFT
        assertThat(neu().verarbeitungBeginnen().verarbeitungBeginnen().status()).isEqualTo(Status.LAEUFT);
    }

    @Test
    void erkannte_person_ueberschreibt_keine_manuelle_zuordnung() {
        var manuell = PersonId.neu();
        var vorgeschlagen = PersonId.neu();
        assertThat(neu().personVorschlagen(vorgeschlagen).personen()).containsExactly(vorgeschlagen);
        var mitPerson = Dokument.erfasst(DokumentId.neu(), "x", Set.of(manuell), Instant.EPOCH, "d", List.of(original()));
        assertThat(mitPerson.personVorschlagen(vorgeschlagen).personen()).containsExactly(manuell);
    }

    @Test
    void einordnen_setzt_art_ordner_und_personen() {
        var ordner = de.hausakte.archive.OrdnerId.neu();
        var person = PersonId.neu();
        var d = neu().einordnen("rechnung", ordner, Set.of(person));
        assertThat(d.art()).isEqualTo("rechnung");
        assertThat(d.ordner()).isEqualTo(ordner);
        assertThat(d.personen()).containsExactly(person);
    }

    @Test
    void als_kann_weg_markieren_entfernt_den_ordner() {
        var d = neu().einordnen("rechnung", de.hausakte.archive.OrdnerId.neu(), Set.of()).kannWegMarkieren("werbung");
        assertThat(d.kannWeg()).isTrue();
        assertThat(d.ordner()).isNull();
        assertThat(d.art()).isEqualTo("werbung");
    }

    @Test
    void nach_der_erkennung_gibt_es_bestaetigen_und_klaerung() {
        var fertig = neu().verarbeitungBeginnen().verarbeitungAbschliessen(Verarbeitung.LEER);
        assertThat(fertig.erkennungAbschliessen(Status.KLAERUNG_NOETIG).status()).isEqualTo(Status.KLAERUNG_NOETIG);
        assertThat(fertig.erkennungAbschliessen(Status.KLAERUNG_NOETIG).erkennungAbschliessen(Status.FERTIG).status())
                .isEqualTo(Status.FERTIG);
        assertThatThrownBy(() -> neu().erkennungAbschliessen(Status.FERTIG)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> fertig.erkennungAbschliessen(Status.LAEUFT)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void zusammenfuehren_haengt_die_originale_weiterer_fotos_als_folgeseiten_an() {
        var erstes = neu().verarbeitungBeginnen().verarbeitungAbschliessen(Verarbeitung.LEER);
        var zweites = new Original(1, "seite2.jpg", Dateiformat.JPG, 10, Pruefsumme.von(new byte[]{2}), "originals/b-1.jpg");
        var drittes = new Original(1, "seite3.jpg", Dateiformat.JPG, 10, Pruefsumme.von(new byte[]{3}), "originals/c-1.jpg");

        var gesamt = erstes.anhaengen(List.of(zweites, drittes));

        assertThat(gesamt.originale()).extracting(Original::nr).containsExactly(1, 2, 3);
        assertThat(gesamt.originale()).extracting(Original::pfad).containsExactly("originals/2026/12/x.jpg", "originals/b-1.jpg", "originals/c-1.jpg");
        assertThat(gesamt.status()).as("muss neu gelesen werden").isEqualTo(Status.WARTET);
    }

    @Test
    void alle_status_haben_deutsche_anzeige() {
        assertThat(Status.KLAERUNG_NOETIG.anzeige()).isEqualTo("Klärung nötig");
        assertThat(Status.LAEUFT.anzeige()).isEqualTo("läuft");
        for (Status s : Status.values()) assertThat(s.anzeige()).isNotBlank();
    }
}
