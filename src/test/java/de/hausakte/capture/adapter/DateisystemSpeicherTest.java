package de.hausakte.capture.adapter;

import de.hausakte.capture.application.DateiZuGross;
import de.hausakte.capture.domain.Speicherpfad;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateisystemSpeicherTest {

    @TempDir
    Path daten;

    final byte[] inhalt = "%PDF-1.7 Testinhalt".getBytes();

    DateisystemSpeicher speicher() {
        return new DateisystemSpeicher(daten);
    }

    @Test
    void zwischenspeichern_liefert_pruefsumme_groesse_und_kopf() {
        var z = speicher().zwischenspeichern(new ByteArrayInputStream(inhalt), 1_000);
        assertThat(z.pruefsumme()).isEqualTo(Pruefsumme.von(inhalt));
        assertThat(z.groesse()).isEqualTo(inhalt.length);
        assertThat(new String(z.kopf())).startsWith("%PDF-");
    }

    @Test
    void uebernehmen_legt_ordner_an_und_laesst_das_original_unveraendert() throws IOException {
        var speicher = speicher();
        var z = speicher.zwischenspeichern(new ByteArrayInputStream(inhalt), 1_000);
        speicher.uebernehmen(z, new Speicherpfad("originals/2026/12/a-1.pdf"));

        Path ziel = daten.resolve("originals/2026/12/a-1.pdf");
        assertThat(Files.readAllBytes(ziel)).isEqualTo(inhalt);
        assertThat(Files.list(daten.resolve("tmp"))).isEmpty();
    }

    @Test
    void zu_grosse_datei_wird_abgebrochen_und_aufgeraeumt() throws IOException {
        assertThatThrownBy(() -> speicher().zwischenspeichern(new ByteArrayInputStream(new byte[2_000]), 1_000))
                .isInstanceOf(DateiZuGross.class);
        assertThat(Files.list(daten.resolve("tmp"))).isEmpty();
    }

    @Test
    void verwerfen_und_loeschen_entfernen_dateien() {
        var speicher = speicher();
        var weg = speicher.zwischenspeichern(new ByteArrayInputStream(inhalt), 1_000);
        speicher.verwerfen(weg);
        var bleibt = speicher.zwischenspeichern(new ByteArrayInputStream(inhalt), 1_000);
        speicher.uebernehmen(bleibt, new Speicherpfad("originals/x.pdf"));
        speicher.loeschen(new Speicherpfad("originals/x.pdf"));

        assertThat(daten.resolve("originals/x.pdf")).doesNotExist();
        assertThatThrownBy(() -> speicher.oeffnen(weg)).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void pfade_ausserhalb_des_datenverzeichnisses_sind_verboten() {
        var speicher = speicher();
        assertThatThrownBy(() -> speicher.loeschen(new Speicherpfad("../ausserhalb.txt")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
