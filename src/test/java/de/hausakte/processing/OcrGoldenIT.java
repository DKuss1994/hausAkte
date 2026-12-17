package de.hausakte.processing;

import de.hausakte.Werkzeuge;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.DokumentKurz;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.archive.VerarbeitungsErgebnis;
import de.hausakte.archive.VerarbeitungsStand;
import de.hausakte.processing.adapter.HeifConvertWandler;
import de.hausakte.processing.adapter.OpenCvBildbearbeitung;
import de.hausakte.processing.adapter.PopplerPdfWerkzeug;
import de.hausakte.processing.adapter.TesseractTexterkennung;
import de.hausakte.processing.application.DokumentVerarbeitung;
import de.hausakte.processing.application.SeitenErgebnis;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Golden-File-Suite mit echten (privaten) Handyfotos aus testdata/private. Läuft nur mit {@code -Pgolden}
 * und nur, wenn die Dateien lokal vorhanden sind. Die erwarteten Textstellen stehen in
 * {@code testdata/private/<fall>/ocr-muss-enthalten.txt} (nicht im Code, weil sie private Daten enthalten).
 */
public class OcrGoldenIT {

    public static final Path PRIVAT = Path.of("testdata/private");

    @TestFactory
    Stream<DynamicTest> echte_fotos_werden_korrekt_gelesen() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(PRIVAT), "Keine privaten Testdaten vorhanden");
        try (Stream<Path> faelle = Files.list(PRIVAT)) {
            return faelle.filter(f -> Files.exists(f.resolve("ocr-muss-enthalten.txt"))).sorted()
                    .map(f -> DynamicTest.dynamicTest(f.getFileName().toString(), () -> pruefe(f)))
                    .toList().stream();
        }
    }

    void pruefe(Path fall) throws Exception {
        Path daten = Werkzeuge.ordner("golden-" + fall.getFileName());
        Path original = daten.resolve("originals/seite-1.jpg");
        Files.createDirectories(original.getParent());
        Files.copy(fall.resolve("seite-1.jpg"), original, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        var ablage = new EinDokument(new OriginalDatei(1, "seite-1.jpg", Dateiformat.JPG, Files.size(original),
                Pruefsumme.von(Files.readAllBytes(original)), "originals/seite-1.jpg"));
        var seiten = new ArrayList<SeitenErgebnis>();
        var bilder = new OpenCvBildbearbeitung();
        var verarbeitung = new DokumentVerarbeitung(ablage, ablage, bilder, new TesseractTexterkennung(Werkzeuge.AUSFUEHRER),
                new PopplerPdfWerkzeug(Werkzeuge.AUSFUEHRER), new HeifConvertWandler(Werkzeuge.AUSFUEHRER),
                (id, s) -> seiten.addAll(s), e -> { }, daten, List.of(3, 4, 6));

        Instant start = Instant.now();
        verarbeitung.bearbeite(ablage.id.wert());
        Duration dauer = Duration.between(start, Instant.now());

        var ergebnis = ablage.ergebnis;
        var seite = seiten.getFirst();
        System.out.printf("%n=== %s: %d s, Variante %s/psm %d, Sicherheit %.1f, Ecken %s, Drehung %d, Messwerte %s, Warnungen %s%n",
                fall.getFileName(), dauer.toSeconds(), seite.lesung().variante(), seite.lesung().psm(),
                ergebnis.konfidenz(), seite.eckenGefunden(), seite.drehung(), bilder.messen(original), ergebnis.warnungen());
        Files.writeString(fall.resolve("ocr-ergebnis.txt"), ergebnis.text());

        String ohneLeerzeichen = ergebnis.text().replaceAll("\\s", "");
        var fehlend = new ArrayList<String>();
        for (String erwartet : Files.readAllLines(fall.resolve("ocr-muss-enthalten.txt"))) {
            if (!erwartet.isBlank() && !ohneLeerzeichen.contains(erwartet.replaceAll("\\s", ""))) fehlend.add(erwartet);
        }
        assertThat(fehlend).as("nicht gefundene Textstellen in %s (Text: %s)", fall.getFileName(), fall.resolve("ocr-ergebnis.txt"))
                .isEmpty();
    }

    /** Minimale Ablage für genau ein Dokument. */
    public static class EinDokument implements Ablage, VerarbeitungsStand {
        public final DokumentId id = DokumentId.neu();
        final DokumentDetail detail;
        public VerarbeitungsErgebnis ergebnis;

        public EinDokument(OriginalDatei original) {
            detail = new DokumentDetail(id, "golden", "wartet", Instant.now(), "test", Set.of(), List.of(original),
                    null, null, null, List.of(), null, null);
        }

        @Override public void anlegen(NeuesDokument dokument) { }
        @Override public Optional<DokumentId> findeNachPruefsumme(Pruefsumme summe) { return Optional.empty(); }
        @Override public List<DokumentKurz> neueste(int anzahl) { return List.of(); }
        @Override public Optional<DokumentDetail> finde(DokumentId gesucht) { return Optional.of(detail); }
        @Override public void verarbeitungBegonnen(DokumentId d) { }
        @Override public void verarbeitungAbgeschlossen(DokumentId d, VerarbeitungsErgebnis e) { ergebnis = e; }
        @Override public void verarbeitungFehlgeschlagen(DokumentId d, String grund) { }
    }
}
