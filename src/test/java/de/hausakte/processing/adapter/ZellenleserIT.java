package de.hausakte.processing.adapter;

import de.hausakte.Werkzeuge;
import de.hausakte.processing.Bereich;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ZellenleserIT {

    @Test
    void liest_eine_zelle_mehrfach_mit_erlaubten_zeichen() {
        Path daten = Werkzeuge.ordner("zellen-" + System.nanoTime());
        Werkzeuge.textbild(daten.resolve("seiten/s/1.jpg"), "19:00 - 06:30   10:30");
        var leser = new OpenCvZellenleser(daten, Werkzeuge.AUSFUEHRER);

        // erste Textzeile: Grundlinie y=200, Schrift 64 px, beginnt bei x=150
        var lesungen = leser.lesen("seiten/s/1.jpg", new Bereich(140, 130, 440, 90), "0123456789:.-");

        assertThat(lesungen).hasSize(6);
        assertThat(lesungen.stream().map(l -> l.replaceAll("\\s", "")).filter(l -> l.contains("19:00-06:30")).count())
                .as("Mehrheit der Lesungen: %s", lesungen).isGreaterThanOrEqualTo(4);
    }

    @Test
    void bereich_ausserhalb_des_bildes_liefert_nichts() {
        Path daten = Werkzeuge.ordner("zellen-" + System.nanoTime());
        Werkzeuge.textbild(daten.resolve("seiten/s/1.jpg"), "x");
        assertThat(new OpenCvZellenleser(daten, Werkzeuge.AUSFUEHRER).lesen("seiten/s/1.jpg", new Bereich(99999, 0, 10, 10), "0"))
                .isEmpty();
    }
}
