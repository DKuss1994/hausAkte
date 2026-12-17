package de.hausakte.archive.domain;

import de.hausakte.archive.OrdnerId;
import de.hausakte.identity.PersonId;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrdnerbaumTest {

    final PersonId daniel = PersonId.neu();
    final Ordnerbaum baum = new Ordnerbaum(List.of());

    @Test
    void ordner_anlegen_und_pfad_bestimmen() {
        var wurzel = baum.personenordner(daniel, "Daniel Mustermann");
        var arbeit = baum.anlegen(wurzel, "Arbeit");
        var gehalt = baum.anlegen(arbeit, "Gehaltsabrechnungen");
        assertThat(baum.pfad(gehalt)).isEqualTo("Daniel Mustermann / Arbeit / Gehaltsabrechnungen");
        assertThat(baum.kinder(wurzel)).extracting(Ordner::name).containsExactly("Arbeit");
    }

    @Test
    void namen_muessen_gueltig_und_unter_geschwistern_eindeutig_sein() {
        var haushalt = baum.anlegen(null, "Haushalt");
        baum.anlegen(haushalt, "Wohnen");
        assertThatThrownBy(() -> baum.anlegen(haushalt, " wohnen ")).isInstanceOf(OrdnerFehler.class)
                .hasMessage("Den Ordner „wohnen“ gibt es hier schon.");
        assertThatThrownBy(() -> baum.anlegen(haushalt, "  ")).isInstanceOf(OrdnerFehler.class);
        assertThatThrownBy(() -> baum.anlegen(haushalt, "a/b")).isInstanceOf(OrdnerFehler.class);
        var auto = baum.anlegen(haushalt, "Auto");
        assertThatThrownBy(() -> baum.umbenennen(auto, "Wohnen")).isInstanceOf(OrdnerFehler.class);
    }

    @Test
    void ordner_kann_nicht_in_sich_selbst_oder_einen_unterordner_verschoben_werden() {
        var a = baum.anlegen(null, "A");
        var b = baum.anlegen(a, "B");
        var c = baum.anlegen(b, "C");
        assertThatThrownBy(() -> baum.verschieben(a, c)).isInstanceOf(OrdnerFehler.class)
                .hasMessageContaining("Unterordner");
        assertThatThrownBy(() -> baum.verschieben(a, a)).isInstanceOf(OrdnerFehler.class);
        baum.verschieben(c, a);
        assertThat(baum.pfad(c)).isEqualTo("A / C");
    }

    @Test
    void anzahl_zaehlt_unterordner_mit_und_nur_leere_ordner_sind_loeschbar() {
        var a = baum.anlegen(null, "A");
        var b = baum.anlegen(a, "B");
        Map<OrdnerId, Integer> direkt = Map.of(b, 3);
        assertThat(baum.anzahlMitUnterordnern(a, direkt)).isEqualTo(3);
        assertThatThrownBy(() -> baum.pruefeLoeschbar(a, direkt)).isInstanceOf(OrdnerFehler.class)
                .hasMessageContaining("3 Dokumente");
        var leer = baum.anlegen(null, "Leer");
        baum.pruefeLoeschbar(leer, direkt);
    }

    @Test
    void vorlage_mit_person_und_jahr_legt_fehlende_ordner_an() {
        var ziel = baum.sicherstellen("{person}/Arbeit/Gehaltsabrechnungen/{jahr}", daniel, "Daniel Mustermann", LocalDate.of(2026, 2, 28));
        assertThat(baum.pfad(ziel)).isEqualTo("Daniel Mustermann / Arbeit / Gehaltsabrechnungen / 2026");
        var nochmal = baum.sicherstellen("{person}/Arbeit/Gehaltsabrechnungen/{jahr}", daniel, "Daniel Mustermann", LocalDate.of(2026, 3, 1));
        assertThat(nochmal).isEqualTo(ziel);
        assertThat(baum.alle()).hasSize(4);
    }

    @Test
    void personenordner_bleibt_nach_umbenennen_der_person_derselbe() {
        var wurzel = baum.personenordner(daniel, "Daniel");
        baum.umbenennen(wurzel, "Daniel Mustermann");
        assertThat(baum.sicherstellen("{person}/Bundeswehr", daniel, "Daniel Mustermann", LocalDate.of(2026, 1, 1)))
                .satisfies(id -> assertThat(baum.pfad(id)).isEqualTo("Daniel Mustermann / Bundeswehr"));
    }

    @Test
    void vorlage_ohne_person_beginnt_oben_und_kennt_den_monat() {
        var ziel = baum.sicherstellen("Haushalt/Rechnungen/{jahr}-{monat}", null, null, LocalDate.of(2026, 12, 5));
        assertThat(baum.pfad(ziel)).isEqualTo("Haushalt / Rechnungen / 2026-12");
    }

    @Test
    void vorlage_mit_person_aber_ohne_bekannte_person_landet_unter_unsortiert() {
        var ziel = baum.sicherstellen("{person}/Arbeit", null, null, LocalDate.of(2026, 1, 1));
        assertThat(baum.pfad(ziel)).isEqualTo("Unsortiert / Arbeit");
    }
}
