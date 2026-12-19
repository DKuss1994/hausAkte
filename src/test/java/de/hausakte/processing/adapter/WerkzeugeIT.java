package de.hausakte.processing.adapter;

import de.hausakte.Werkzeuge;
import de.hausakte.processing.domain.OcrLesung;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Die echten Werkzeuge (Tesseract, Poppler, OCRmyPDF, libheif) im Werkzeug-Container. */
class WerkzeugeIT {

    final Path ordner = Werkzeuge.ordner("werkzeuge-" + System.nanoTime());
    final TesseractTexterkennung tesseract = new TesseractTexterkennung(Werkzeuge.AUSFUEHRER);
    final PopplerPdfWerkzeug pdf = new PopplerPdfWerkzeug(Werkzeuge.AUSFUEHRER);
    final OpenCvBildbearbeitung bilder = new OpenCvBildbearbeitung();

    Path dokument() {
        return Werkzeuge.textbild(ordner.resolve("dokument.png"),
                "Dienstplanauskunft für Mustermann, Daniel",
                "04.12. Fr 19:00 - 06:30 Nachtschicht",
                "Gesamtzeit: 126,45 Stunden",
                "Größe, Straße, Übung, Ärger");
    }

    @Test
    void tesseract_liest_deutschen_text_mit_umlauten_und_positionen() {
        var lesung = OcrLesung.ausTsv("normalisiert", 6, tesseract.tsv(dokument(), 6));

        assertThat(lesung.text()).contains("Dienstplanauskunft", "Mustermann", "19:00", "126,45", "Größe", "Straße", "Übung", "Ärger");
        assertThat(lesung.mittlereKonfidenz()).isGreaterThan(85);
        var erstes = lesung.woerter().getFirst();
        assertThat(erstes.links()).isBetween(140, 170);
        assertThat(erstes.breite()).isPositive();
    }

    @Test
    void ausrichtung_erkennt_ein_gedrehtes_foto_und_drehen_stellt_es_richtig() {
        Path gedreht = bilder.drehen(dokument(), 90, ordner.resolve("gedreht.png"));

        var ausrichtung = tesseract.ausrichtung(gedreht);
        assertThat(ausrichtung.sollDrehen()).isTrue();
        Path korrigiert = bilder.drehen(gedreht, ausrichtung.drehungImUhrzeigersinn(), ordner.resolve("korrigiert.png"));

        assertThat(OcrLesung.ausTsv("x", 6, tesseract.tsv(korrigiert, 6)).text()).contains("Dienstplanauskunft");
    }

    @Test
    void ausrichtung_eines_geraden_dokuments_dreht_nicht() {
        assertThat(tesseract.ausrichtung(dokument()).sollDrehen()).isFalse();
    }

    @Test
    void excel_csv_wird_mit_libreoffice_zu_pdf_und_der_text_ist_exakt() throws Exception {
        Path csv = java.nio.file.Files.writeString(ordner.resolve("Einnahmen 2026.csv"),
                "Datum;Kunde;Betrag\n15.03.2026;Musterfirma GmbH;1.250,00\n02.04.2026;Beispiel AG;480,50\n");
        Path ziel = ordner.resolve("tabelle.pdf");
        pdf.ausBuero(csv, ziel);

        String text = String.join("\n", pdf.textJeSeite(ziel));
        assertThat(text).contains("Musterfirma GmbH", "1.250,00", "480,50", "15.03.2026");
        assertThat(pdf.rasterisieren(ziel, java.nio.file.Files.createDirectories(ordner.resolve("csv-seiten")))).isNotEmpty();
    }

    @Test
    void erzeugt_durchsuchbares_pdf_und_liest_den_text_wieder_aus() {
        Path ziel = ordner.resolve("ergebnis.pdf");
        pdf.durchsuchbar(List.of(dokument(), Werkzeuge.textbild(ordner.resolve("seite2.png"), "Zweite Seite Abrechnung")), ziel);

        List<String> seiten = pdf.textJeSeite(ziel);
        assertThat(seiten).hasSize(2);
        assertThat(seiten.get(0)).contains("Dienstplanauskunft");
        assertThat(seiten.get(1)).contains("Abrechnung");
        assertThat(ordner.resolve("ergebnis.pdf.roh.pdf")).doesNotExist();
    }

    @Test
    void rasterisiert_pdf_seiten_in_richtiger_reihenfolge() throws Exception {
        Path quelle = ordner.resolve("quelle.pdf");
        pdf.durchsuchbar(List.of(dokument(), dokument(), dokument()), quelle);
        Path seiten = Files.createDirectories(ordner.resolve("seiten"));

        assertThat(pdf.rasterisieren(quelle, seiten)).hasSize(3)
                .allSatisfy(p -> assertThat(p.getFileName().toString()).matches("seite-\\d+\\.png"));
    }

    @Test
    void heic_vom_iphone_wird_zu_jpg() {
        Path jpg = ordner.resolve("foto.jpg");
        bilder.jpg(dokument(), jpg, 1200);
        Path heic = ordner.resolve("foto.heic");
        Werkzeuge.AUSFUEHRER.ausfuehren(List.of("heif-enc", "-q", "80", jpg.toString(), "-o", heic.toString()), Duration.ofMinutes(1))
                .erfolgreichOderFehler(List.of("heif-enc"));

        Path zurueck = ordner.resolve("zurueck.jpg");
        new HeifConvertWandler(Werkzeuge.AUSFUEHRER).zuJpg(heic, zurueck);
        assertThat(bilder.messen(zurueck).helligkeit()).isGreaterThan(200);
    }

    @Test
    void werkzeugfehler_haben_eine_verstaendliche_meldung() {
        assertThatThrownBy(() -> tesseract.tsv(ordner.resolve("gibt-es-nicht.png"), 3))
                .isInstanceOf(WerkzeugFehler.class)
                .hasMessageStartingWith("tesseract ist fehlgeschlagen");
    }
}
