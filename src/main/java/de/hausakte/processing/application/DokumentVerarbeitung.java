package de.hausakte.processing.application;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.archive.VerarbeitungsErgebnis;
import de.hausakte.archive.VerarbeitungsStand;
import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.processing.OcrAbgeschlossen;
import de.hausakte.processing.domain.Ausrichtung;
import de.hausakte.processing.domain.BildQualitaet;
import de.hausakte.processing.domain.OcrLesung;
import de.hausakte.processing.domain.Textebene;
import de.hausakte.processing.domain.Warnung;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Verarbeitet ein Dokument: Seiten gewinnen (Foto, HEIC, PDF), aufbereiten, mehrfach lesen, beste Lesung wählen,
 * durchsuchbares PDF und Vorschau erzeugen. Genauigkeit vor Geschwindigkeit.
 */
public class DokumentVerarbeitung implements JobBearbeiter {

    public static final String SCHRITT = "OCR";
    static final int SEITENBILD_BREITE = 2480; // A4 bei 300 dpi
    static final int VORSCHAU_BREITE = 400;
    static final String SEITENTRENNER = "\n\f\n";
    /** Ab dieser mittleren OCR-Konfidenz gilt eine Seite schon nach dem ersten Durchgang als sicher gelesen. */
    static final double SEHR_SICHER = 88;

    private record Seitenbild(int nr, Path bild) {
    }

    private final Ablage ablage;
    private final VerarbeitungsStand stand;
    private final Bildbearbeitung bilder;
    private final Texterkennung ocr;
    private final PdfWerkzeug pdf;
    private final HeicWandler heic;
    private final SeitenRepository seiten;
    private final Ereignisse ereignisse;
    private final Path daten;
    private final List<Integer> seitenmodi;

    public DokumentVerarbeitung(Ablage ablage, VerarbeitungsStand stand, Bildbearbeitung bilder, Texterkennung ocr,
                                PdfWerkzeug pdf, HeicWandler heic, SeitenRepository seiten, Ereignisse ereignisse,
                                Path daten, List<Integer> seitenmodi) {
        this.ablage = ablage;
        this.stand = stand;
        this.bilder = bilder;
        this.ocr = ocr;
        this.pdf = pdf;
        this.heic = heic;
        this.seiten = seiten;
        this.ereignisse = ereignisse;
        this.daten = daten;
        this.seitenmodi = List.copyOf(seitenmodi);
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        DokumentId id = new DokumentId(dokumentId);
        DokumentDetail dokument = ablage.finde(id)
                .orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
        stand.verarbeitungBegonnen(id);
        Path arbeit = arbeitsverzeichnis(id);
        try {
            stand.verarbeitungAbgeschlossen(id, verarbeite(id, dokument, arbeit));
        } finally {
            loeschen(arbeit);
        }
        ereignisse.veroeffentlichen(new OcrAbgeschlossen(id));
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        stand.verarbeitungFehlgeschlagen(new DokumentId(dokument), grund);
    }

    private VerarbeitungsErgebnis verarbeite(DokumentId id, DokumentDetail dokument, Path arbeit) {
        String pdfPfad = "pdf/" + id + ".pdf";
        String vorschauPfad = "thumbs/" + id + ".jpg";

        // Büro-Datei (Excel, Word, CSV): mit LibreOffice zu PDF, Text direkt aus dem PDF – keine OCR, keine Lesefehler
        if (dokument.originale().size() == 1 && dokument.originale().getFirst().format().istBuero()) {
            Path original = daten.resolve(dokument.originale().getFirst().pfad());
            Path umgewandelt = arbeit.resolve("buero.pdf");
            pdf.ausBuero(original, umgewandelt);
            List<String> texte = pdf.textJeSeite(umgewandelt);
            kopieren(umgewandelt, daten.resolve(pdfPfad));
            List<Path> seitenbilder = pdf.rasterisieren(umgewandelt, verzeichnis(arbeit.resolve("vorschau")));
            bilder.jpg(seitenbilder.getFirst(), verzeichnisFuer(daten.resolve(vorschauPfad)), VORSCHAU_BREITE);
            seiten.speichern(id, List.of());
            return new VerarbeitungsErgebnis(String.join(SEITENTRENNER, texte).strip(), pdfPfad, vorschauPfad, List.of(), 100.0);
        }

        // Sonderfall: genau ein digitales PDF mit Textebene – Text direkt übernehmen, keine OCR nötig
        if (dokument.originale().size() == 1 && dokument.originale().getFirst().format() == de.hausakte.shared.Dateiformat.PDF) {
            Path original = daten.resolve(dokument.originale().getFirst().pfad());
            List<String> texte = pdf.textJeSeite(original);
            if (Textebene.reicht(texte)) {
                kopieren(original, daten.resolve(pdfPfad));
                List<Path> seitenbilder = pdf.rasterisieren(original, verzeichnis(arbeit.resolve("vorschau")));
                bilder.jpg(seitenbilder.getFirst(), verzeichnisFuer(daten.resolve(vorschauPfad)), VORSCHAU_BREITE);
                seiten.speichern(id, List.of());
                return new VerarbeitungsErgebnis(String.join(SEITENTRENNER, texte).strip(), pdfPfad, vorschauPfad,
                        List.of(), 100.0);
            }
        }

        List<Seitenbild> seitenbilder = seitenbilder(dokument, arbeit);
        var ergebnisse = new ArrayList<SeitenErgebnis>();
        var anzeigebilder = new ArrayList<Path>();
        for (Seitenbild s : seitenbilder) {
            ergebnisse.add(seiteVerarbeiten(id, s, arbeit, anzeigebilder));
        }
        seiten.speichern(id, ergebnisse);

        pdf.durchsuchbar(anzeigebilder, verzeichnisFuer(daten.resolve(pdfPfad)));
        bilder.jpg(anzeigebilder.getFirst(), verzeichnisFuer(daten.resolve(vorschauPfad)), VORSCHAU_BREITE);

        String text = String.join(SEITENTRENNER, ergebnisse.stream().map(e -> e.lesung().text()).toList());
        return new VerarbeitungsErgebnis(text, pdfPfad, vorschauPfad, warnungen(ergebnisse), konfidenz(ergebnisse));
    }

    private List<Seitenbild> seitenbilder(DokumentDetail dokument, Path arbeit) {
        var liste = new ArrayList<Path>();
        for (OriginalDatei o : dokument.originale()) {
            Path datei = daten.resolve(o.pfad());
            switch (o.format()) {
                case JPG, PNG -> liste.add(datei);
                case HEIC -> {
                    Path jpg = arbeit.resolve("original-" + o.nr() + ".jpg");
                    heic.zuJpg(datei, jpg);
                    liste.add(jpg);
                }
                case PDF -> liste.addAll(pdf.rasterisieren(datei, verzeichnis(arbeit.resolve("pdf-" + o.nr()))));
                default -> throw new IllegalStateException("Format " + o.format() + " kann nicht verarbeitet werden.");
            }
        }
        var seitenbilder = new ArrayList<Seitenbild>();
        for (int i = 0; i < liste.size(); i++) seitenbilder.add(new Seitenbild(i + 1, liste.get(i)));
        return seitenbilder;
    }

    /** Ergebnis für eine Bildquelle (entzerrt oder unentzerrt). */
    private record Kandidat(OcrLesung lesung, Path anzeige, boolean entzerrt, int drehung) {
    }

    private SeitenErgebnis seiteVerarbeiten(DokumentId id, Seitenbild seite, Path arbeit, List<Path> anzeigebilder) {
        String praefix = "s" + seite.nr();
        List<Warnung> warnungen = BildQualitaet.bewerte(bilder.messen(seite.bild()));
        Entzerrung entzerrt = bilder.entzerren(seite.bild(), arbeit.resolve(praefix + "-entzerrt.png"));
        var kandidaten = new ArrayList<Kandidat>();
        kandidaten.add(lesen(entzerrt.bild(), entzerrt.eckenGefunden(), arbeit, praefix));
        if (entzerrt.eckenGefunden() && kandidaten.getFirst().lesung().mittlereKonfidenz() < SEHR_SICHER) {
            // Absicherung gegen falsch erkannte Ecken (z. B. Schattenkante): auch das unentzerrte Foto lesen
            kandidaten.add(lesen(seite.bild(), false, arbeit, praefix + "-roh"));
        }
        OcrLesung besteLesung = OcrLesung.beste(kandidaten.stream().map(Kandidat::lesung).toList());
        Kandidat bester = kandidaten.stream().filter(k -> k.lesung() == besteLesung).findFirst().orElseThrow();
        String bildPfad = "seiten/" + id + "/" + seite.nr() + ".jpg";
        bilder.jpg(bester.anzeige(), verzeichnisFuer(daten.resolve(bildPfad)), SEITENBILD_BREITE);
        anzeigebilder.add(daten.resolve(bildPfad));
        return new SeitenErgebnis(seite.nr(), bildPfad, warnungen, bester.entzerrt(), bester.drehung(), bester.lesung());
    }

    private Kandidat lesen(Path bild, boolean entzerrt, Path arbeit, String praefix) {
        Path gerade = bild;
        int drehung = 0;
        Ausrichtung ausrichtung = ocr.ausrichtung(bild);
        if (ausrichtung.sollDrehen()) {
            drehung = ausrichtung.drehungImUhrzeigersinn();
            gerade = bilder.drehen(bild, drehung, arbeit.resolve(praefix + "-gedreht.png"));
        }
        Varianten varianten = bilder.varianten(gerade, arbeit, praefix);
        // Erster Durchgang: erste Variante, erster Modus. Ist er sehr sicher, genügt das (spart viel Rechenzeit).
        Variante erste = varianten.liste().getFirst();
        OcrLesung schnell = OcrLesung.ausTsv(erste.name(), seitenmodi.getFirst(), ocr.tsv(erste.bild(), seitenmodi.getFirst()));
        if (schnell.mittlereKonfidenz() >= SEHR_SICHER && schnell.text().length() >= 20) {
            return new Kandidat(schnell, varianten.anzeige(), entzerrt, drehung);
        }
        var lesungen = new ArrayList<OcrLesung>();
        lesungen.add(schnell);
        for (Variante v : varianten.liste()) {
            for (int psm : seitenmodi) {
                if (v == erste && psm == seitenmodi.getFirst()) continue; // schon gelesen
                lesungen.add(OcrLesung.ausTsv(v.name(), psm, ocr.tsv(v.bild(), psm)));
            }
        }
        lesungen.add(OcrLesung.kombiniert(lesungen)); // zeilenweise das Beste aus allen Varianten
        return new Kandidat(OcrLesung.beste(lesungen), varianten.anzeige(), entzerrt, drehung);
    }

    private static List<String> warnungen(List<SeitenErgebnis> ergebnisse) {
        var texte = new LinkedHashSet<String>();
        for (SeitenErgebnis e : ergebnisse) {
            for (Warnung w : e.warnungen()) {
                texte.add(ergebnisse.size() > 1 ? "Seite " + e.nr() + ": " + w.text() : w.text());
            }
        }
        return List.copyOf(texte);
    }

    /** Mittlere Konfidenz über alle Seiten, gewichtet nach Zeichenzahl. */
    private static double konfidenz(List<SeitenErgebnis> ergebnisse) {
        double summe = 0;
        int zeichen = 0;
        for (SeitenErgebnis e : ergebnisse) {
            int z = e.lesung().text().length();
            summe += e.lesung().mittlereKonfidenz() * z;
            zeichen += z;
        }
        return zeichen == 0 ? 0 : Math.round(summe / zeichen * 10) / 10.0;
    }

    private Path arbeitsverzeichnis(DokumentId id) {
        try {
            return Files.createTempDirectory(verzeichnis(daten.resolve("arbeit")), id + "-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path verzeichnis(Path ordner) {
        try {
            return Files.createDirectories(ordner);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path verzeichnisFuer(Path datei) {
        verzeichnis(datei.getParent());
        return datei;
    }

    private static void kopieren(Path quelle, Path ziel) {
        try {
            Files.copy(quelle, verzeichnisFuer(ziel), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void loeschen(Path ordner) {
        try (Stream<Path> inhalt = Files.walk(ordner)) {
            inhalt.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            // Aufräumen ist best effort
        }
    }
}
