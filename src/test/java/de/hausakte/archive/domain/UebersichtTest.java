package de.hausakte.archive.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OrdnerId;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UebersichtTest {

    final Ordnerbaum baum = new Ordnerbaum(List.of());
    final OrdnerId daniel = baum.anlegen(null, "Daniel Mustermann");
    final OrdnerId arbeit = baum.anlegen(daniel, "Arbeit");
    final OrdnerId haushalt = baum.anlegen(null, "Haushalt");

    final List<Uebersicht.Eintrag> dokumente = List.of(
            new Uebersicht.Eintrag(DokumentId.neu(), "Dienstplan Dezember", arbeit, "dienstplan", "Dienstplan", "Daniel Mustermann",
                    LocalDate.of(2026, 12, 1), false),
            new Uebersicht.Eintrag(DokumentId.neu(), "Abrechnung 02.2026", arbeit, "gehaltsabrechnung", "Gehaltsabrechnung", "Daniel Mustermann",
                    LocalDate.of(2026, 2, 28), true),
            new Uebersicht.Eintrag(DokumentId.neu(), "Stromrechnung", haushalt, "rechnung", "Rechnung", "Haushalt",
                    LocalDate.of(2025, 11, 3), false),
            new Uebersicht.Eintrag(DokumentId.neu(), "Foto ohne Ordner", null, null, null, "", LocalDate.of(2026, 12, 15), true));

    @Test
    void ordnersicht_zaehlt_dokumente_klaerungen_und_neuestes_datum_je_knoten() {
        var wurzeln = Uebersicht.nachOrdnern(baum, dokumente);

        assertThat(wurzeln).extracting(Uebersicht.Knoten::name).containsExactly("Daniel Mustermann", "Haushalt", "Noch nicht einsortiert");
        var d = wurzeln.getFirst();
        assertThat(d.anzahl()).isEqualTo(2);
        assertThat(d.klaerungen()).isEqualTo(1);
        assertThat(d.neuestes()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(d.kinder().getFirst().name()).isEqualTo("Arbeit");
        assertThat(d.kinder().getFirst().dokumente()).extracting(Uebersicht.Eintrag::titel)
                .containsExactly("Dienstplan Dezember", "Abrechnung 02.2026");
    }

    @Test
    void leere_ordner_erscheinen_mit_null() {
        baum.anlegen(haushalt, "Auto");
        var auto = Uebersicht.nachOrdnern(baum, dokumente).get(1).kinder().getFirst();
        assertThat(auto.name()).isEqualTo("Auto");
        assertThat(auto.anzahl()).isZero();
        assertThat(auto.neuestes()).isNull();
    }

    @Test
    void artsicht_gruppiert_nach_art_und_jahr() {
        var wurzeln = Uebersicht.nachArt(dokumente);
        assertThat(wurzeln).extracting(Uebersicht.Knoten::name)
                .containsExactly("Dienstplan", "Gehaltsabrechnung", "Rechnung", "Noch nicht erkannt");
        assertThat(wurzeln.getFirst().kinder()).extracting(Uebersicht.Knoten::name).containsExactly("2026");
    }

    @Test
    void zeitsicht_gruppiert_nach_jahr_und_monat_neueste_zuerst() {
        var wurzeln = Uebersicht.nachZeit(dokumente);
        assertThat(wurzeln).extracting(Uebersicht.Knoten::name).containsExactly("2026", "2025");
        assertThat(wurzeln.getFirst().kinder()).extracting(Uebersicht.Knoten::name).containsExactly("Dezember", "Februar");
        assertThat(wurzeln.getFirst().anzahl()).isEqualTo(3);
    }

    @Test
    void inventarliste_als_csv_und_markdown() {
        String csv = Uebersicht.alsCsv(baum, dokumente);
        assertThat(csv).startsWith("pfad;titel;dokumentart;person;datum\r\n")
                .contains("Daniel Mustermann / Arbeit;Dienstplan Dezember;Dienstplan;Daniel Mustermann;01.12.2026\r\n")
                .contains("Noch nicht einsortiert;Foto ohne Ordner;;;15.12.2026\r\n");
        String md = Uebersicht.alsMarkdown(Uebersicht.nachOrdnern(baum, dokumente));
        assertThat(md).contains("- **Daniel Mustermann** (2)\n  - **Arbeit** (2)\n    - Dienstplan Dezember (01.12.2026)\n");
    }
}
