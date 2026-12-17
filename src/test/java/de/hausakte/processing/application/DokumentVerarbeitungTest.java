package de.hausakte.processing.application;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.DokumentKurz;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.archive.VerarbeitungsErgebnis;
import de.hausakte.archive.VerarbeitungsStand;
import de.hausakte.processing.OcrAbgeschlossen;
import de.hausakte.processing.domain.Ausrichtung;
import de.hausakte.processing.domain.Messwerte;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DokumentVerarbeitungTest {

    static final String KOPF = "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext\n";

    static String tsv(double konfidenz, String... woerter) {
        var sb = new StringBuilder(KOPF);
        for (int i = 0; i < woerter.length; i++) {
            sb.append("5\t1\t1\t1\t1\t").append(i + 1).append("\t10\t10\t50\t20\t").append(konfidenz).append('\t')
                    .append(woerter[i]).append('\n');
        }
        return sb.toString();
    }

    static void schreibe(Path datei) {
        try {
            Files.createDirectories(datei.getParent());
            Files.writeString(datei, "x");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // --- Fakes ---------------------------------------------------------------------------------------------------

    class FakeAblage implements Ablage, VerarbeitungsStand {
        DokumentDetail detail;
        final List<String> verlauf = new ArrayList<>();
        VerarbeitungsErgebnis ergebnis;
        String fehlergrund;

        @Override public void anlegen(NeuesDokument dokument) { }
        @Override public Optional<DokumentId> findeNachPruefsumme(Pruefsumme summe) { return Optional.empty(); }
        @Override public List<DokumentKurz> neueste(int anzahl) { return List.of(); }
        @Override public Optional<DokumentDetail> finde(DokumentId id) { return Optional.ofNullable(detail); }
        @Override public void verarbeitungBegonnen(DokumentId id) { verlauf.add("begonnen"); }
        @Override public void verarbeitungAbgeschlossen(DokumentId id, VerarbeitungsErgebnis e) { verlauf.add("fertig"); ergebnis = e; }
        @Override public void verarbeitungFehlgeschlagen(DokumentId id, String grund) { verlauf.add("fehler"); fehlergrund = grund; }
    }

    class FakeBild implements Bildbearbeitung {
        Messwerte messwerte = new Messwerte(400, 170, 60);
        boolean eckenGefunden = true;
        final List<Integer> drehungen = new ArrayList<>();
        final List<Path> jpgZiele = new ArrayList<>();

        @Override public Messwerte messen(Path foto) { return messwerte; }
        @Override public Entzerrung entzerren(Path foto, Path ziel) { schreibe(ziel); return new Entzerrung(ziel, eckenGefunden); }
        @Override public Path drehen(Path bild, int grad, Path ziel) { drehungen.add(grad); schreibe(ziel); return ziel; }
        @Override public Varianten varianten(Path bild, Path ordner, String praefix) {
            var liste = new ArrayList<Variante>();
            for (String name : List.of("normalisiert", "sw", "kontrast")) {
                Path p = ordner.resolve(praefix + "-" + name + ".png");
                schreibe(p);
                liste.add(new Variante(name, p));
            }
            return new Varianten(liste.getFirst().bild(), liste);
        }
        @Override public void jpg(Path quelle, Path ziel, int maxBreite) { schreibe(ziel); jpgZiele.add(ziel); }
    }

    class FakeOcr implements Texterkennung {
        String osd = "Rotate: 0\nOrientation confidence: 9.0\n";
        final Map<String, String> antworten = new HashMap<>();
        final Map<String, String> antwortenNachDatei = new HashMap<>();
        int aufrufe;
        RuntimeException fehler;

        @Override public Ausrichtung ausrichtung(Path bild) { return Ausrichtung.ausOsd(osd); }
        @Override public String tsv(Path bild, int psm) {
            if (fehler != null) throw fehler;
            aufrufe++;
            String datei = bild.getFileName().toString();
            if (antwortenNachDatei.containsKey(datei + psm)) return antwortenNachDatei.get(datei + psm);
            String variante = bild.getFileName().toString().replaceAll(".*-(\\w+)\\.png", "$1");
            return antworten.getOrDefault(variante + psm, DokumentVerarbeitungTest.tsv(30, "Müll"));
        }
    }

    class FakePdf implements PdfWerkzeug {
        List<String> textebene = List.of("");
        int seiten = 1;
        List<Path> durchsuchbarAus;

        @Override public List<String> textJeSeite(Path pdf) { return textebene; }
        @Override public List<Path> rasterisieren(Path pdf, Path ordner) {
            var bilder = new ArrayList<Path>();
            for (int i = 1; i <= seiten; i++) {
                Path p = ordner.resolve("seite-" + i + ".png");
                schreibe(p);
                bilder.add(p);
            }
            return bilder;
        }
        @Override public void durchsuchbar(List<Path> bilder, Path ziel) { durchsuchbarAus = bilder; schreibe(ziel); }
    }

    @TempDir Path daten;
    final FakeAblage ablage = new FakeAblage();
    final FakeBild bild = new FakeBild();
    final FakeOcr ocr = new FakeOcr();
    final FakePdf pdf = new FakePdf();
    final List<Path> heicKonvertiert = new ArrayList<>();
    final List<SeitenErgebnis> gespeicherteSeiten = new ArrayList<>();
    final List<Object> ereignisse = new ArrayList<>();
    final DokumentId id = DokumentId.neu();
    DokumentVerarbeitung verarbeitung;

    @BeforeEach
    void vorbereiten() {
        verarbeitung = new DokumentVerarbeitung(ablage, ablage, bild, ocr, pdf,
                (heic, ziel) -> { heicKonvertiert.add(heic); schreibe(ziel); },
                (dokument, seiten) -> gespeicherteSeiten.addAll(seiten), ereignisse::add, daten, List.of(3, 6));
        ocr.antworten.put("normalisiert6", tsv(92, "Dienstplanauskunft", "Dezember"));
        ocr.antworten.put("sw3", tsv(60, "Dienstplanauskunlt"));
    }

    void dokumentMit(Dateiformat... formate) {
        var originale = new ArrayList<OriginalDatei>();
        for (int i = 0; i < formate.length; i++) {
            String pfad = "originals/2026/12/" + id + "-" + (i + 1) + "." + formate[i].endung();
            schreibe(daten.resolve(pfad));
            originale.add(new OriginalDatei(i + 1, "datei." + formate[i].endung(), formate[i], 1, Pruefsumme.von(new byte[]{(byte) i}), pfad));
        }
        ablage.detail = new DokumentDetail(id, "x", "wartet", Instant.EPOCH, "daniel", Set.of(), originale,
                null, null, null, List.of(), null, null);
    }

    @Test
    void foto_wird_aufbereitet_mehrfach_gelesen_und_die_beste_lesung_gewinnt() throws Exception {
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());

        assertThat(ablage.verlauf).containsExactly("begonnen", "fertig");
        assertThat(ocr.aufrufe).as("3 Varianten × 2 Seitenmodi; entzerrt sehr sicher (92 %) → unentzerrt nicht nötig").isEqualTo(6);
        assertThat(ablage.ergebnis.text()).isEqualTo("Dienstplanauskunft Dezember");
        assertThat(ablage.ergebnis.konfidenz()).isEqualTo(92.0);
        assertThat(gespeicherteSeiten).singleElement().satisfies(s -> {
            assertThat(s.lesung().variante()).isEqualTo("normalisiert");
            assertThat(s.lesung().psm()).isEqualTo(6);
            assertThat(s.bildPfad()).isEqualTo("seiten/" + id + "/1.jpg");
        });
        assertThat(ereignisse).containsExactly(new OcrAbgeschlossen(id));
    }

    @Test
    void sehr_sicher_gelesene_seite_braucht_keine_weiteren_durchgaenge() throws Exception {
        ocr.antworten.put("normalisiert3", tsv(95, "Rechnung", "Stadtwerke", "Musterstadt"));
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());

        assertThat(ocr.aufrufe).as("ein Durchgang genügt").isEqualTo(1);
        assertThat(ablage.ergebnis.text()).isEqualTo("Rechnung Stadtwerke Musterstadt");
    }

    @Test
    void ohne_gefundene_ecken_wird_nur_einmal_gelesen() throws Exception {
        bild.eckenGefunden = false;
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());
        assertThat(ocr.aufrufe).isEqualTo(6);
    }

    @Test
    void falsch_erkannte_ecken_schaden_nicht_weil_auch_das_unentzerrte_foto_gelesen_wird() throws Exception {
        // Entzerrt ergibt Müll (falsches Viereck, z. B. am Rand eines Schattens), unentzerrt ist gut lesbar
        ocr.antworten.clear();
        ocr.antwortenNachDatei.put("s1-roh-normalisiert.png3", tsv(90, "Lohn-", "und", "Gehaltsabrechnung", "2.384,34"));
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());

        assertThat(ablage.ergebnis.text()).isEqualTo("Lohn- und Gehaltsabrechnung 2.384,34");
        assertThat(gespeicherteSeiten.getFirst().eckenGefunden()).as("verwendet wurde das unentzerrte Foto").isFalse();
    }

    @Test
    void erzeugt_durchsuchbares_pdf_und_vorschau_im_datenverzeichnis() throws Exception {
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());

        assertThat(ablage.ergebnis.pdfPfad()).isEqualTo("pdf/" + id + ".pdf");
        assertThat(ablage.ergebnis.vorschauPfad()).isEqualTo("thumbs/" + id + ".jpg");
        assertThat(daten.resolve(ablage.ergebnis.pdfPfad())).exists();
        assertThat(daten.resolve(ablage.ergebnis.vorschauPfad())).exists();
        assertThat(pdf.durchsuchbarAus).hasSize(1);
    }

    @Test
    void arbeitsverzeichnis_wird_aufgeraeumt() throws Exception {
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());
        try (var reste = Files.list(daten.resolve("arbeit"))) {
            assertThat(reste).isEmpty();
        }
    }

    @Test
    void qualitaetswarnungen_landen_beim_dokument() throws Exception {
        bild.messwerte = new Messwerte(20, 60, 60);
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());
        assertThat(ablage.ergebnis.warnungen()).hasSize(2).anyMatch(w -> w.contains("unscharf"));
    }

    @Test
    void gedrehtes_foto_wird_vor_der_ocr_gedreht() throws Exception {
        ocr.osd = "Rotate: 90\nOrientation confidence: 6.2\n";
        dokumentMit(Dateiformat.JPG);
        verarbeitung.bearbeite(id.wert());
        assertThat(bild.drehungen).as("entzerrt sehr sicher gelesen → nur einmal gedreht").containsExactly(90);
    }

    @Test
    void pdf_mit_textebene_wird_nicht_per_ocr_gelesen() throws Exception {
        pdf.textebene = List.of("Rechnung Stadtwerke Musterstadt Dezember 2026 Betrag 129,00 Euro");
        dokumentMit(Dateiformat.PDF);
        verarbeitung.bearbeite(id.wert());

        assertThat(ocr.aufrufe).isZero();
        assertThat(ablage.ergebnis.text()).contains("Stadtwerke Musterstadt");
        assertThat(ablage.ergebnis.konfidenz()).isEqualTo(100.0);
        assertThat(pdf.durchsuchbarAus).as("Original-PDF wird übernommen").isNull();
        assertThat(daten.resolve("pdf/" + id + ".pdf")).exists();
    }

    @Test
    void gescanntes_pdf_wird_seitenweise_gelesen_und_warnungen_nennen_die_seite() throws Exception {
        pdf.seiten = 2;
        bild.messwerte = new Messwerte(20, 170, 60);
        dokumentMit(Dateiformat.PDF);
        verarbeitung.bearbeite(id.wert());

        assertThat(gespeicherteSeiten).extracting(SeitenErgebnis::nr).containsExactly(1, 2);
        assertThat(ablage.ergebnis.warnungen()).anyMatch(w -> w.startsWith("Seite 2: "));
        assertThat(ablage.ergebnis.text()).contains("\f");
    }

    @Test
    void heic_vom_iphone_wird_vorher_umgewandelt() throws Exception {
        dokumentMit(Dateiformat.HEIC);
        verarbeitung.bearbeite(id.wert());
        assertThat(heicKonvertiert).hasSize(1);
        assertThat(ablage.verlauf).containsExactly("begonnen", "fertig");
    }

    @Test
    void ocr_fehler_wird_weitergereicht_und_trotzdem_aufgeraeumt() throws IOException {
        ocr.fehler = new IllegalStateException("tesseract: Speicher voll");
        dokumentMit(Dateiformat.JPG);
        assertThatThrownBy(() -> verarbeitung.bearbeite(id.wert())).hasMessageContaining("Speicher voll");
        try (var reste = Files.list(daten.resolve("arbeit"))) {
            assertThat(reste).isEmpty();
        }
    }

    @Test
    void endgueltiger_fehlschlag_wird_am_dokument_vermerkt() {
        verarbeitung.endgueltigFehlgeschlagen(id.wert(), "kaputt");
        assertThat(ablage.fehlergrund).isEqualTo("kaputt");
    }

    @Test
    void unbekanntes_dokument_ist_ein_fehler() {
        assertThatThrownBy(() -> verarbeitung.bearbeite(UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
    }
}
