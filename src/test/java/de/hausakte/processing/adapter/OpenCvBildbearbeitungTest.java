package de.hausakte.processing.adapter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OpenCvBildbearbeitungTest {

    @TempDir Path ordner;
    final OpenCvBildbearbeitung bilder = new OpenCvBildbearbeitung();

    @BeforeAll
    static void laden() {
        nu.pattern.OpenCV.loadLocally();
    }

    /** Ein „Foto“: helles, schräg liegendes Blatt (ca. 800 × 1130) mit Textbalken auf dunklem Holzboden. */
    Path foto(String name) {
        Mat bild = new Mat(1600, 1200, CvType.CV_8UC3, new Scalar(40, 60, 90));
        Point[] ecken = {new Point(220, 180), new Point(1010, 230), new Point(980, 1380), new Point(170, 1330)};
        Imgproc.fillPoly(bild, List.of(new MatOfPoint(ecken)), new Scalar(235, 235, 235));
        for (int y = 300; y < 1250; y += 60) {
            Imgproc.rectangle(bild, new Point(300, y), new Point(850, y + 18), new Scalar(20, 20, 20), -1);
        }
        Path p = ordner.resolve(name);
        Imgcodecs.imwrite(p.toString(), bild);
        return p;
    }

    Mat lesen(Path p) {
        return Imgcodecs.imread(p.toString(), Imgcodecs.IMREAD_UNCHANGED);
    }

    @Test
    void findet_das_blatt_und_entzerrt_es() {
        var ergebnis = bilder.entzerren(foto("foto.png"), ordner.resolve("entzerrt.png"));

        assertThat(ergebnis.eckenGefunden()).isTrue();
        Mat entzerrt = lesen(ergebnis.bild());
        assertThat((double) entzerrt.cols()).isCloseTo(800, within(30.0));
        assertThat((double) entzerrt.rows()).isCloseTo(1150, within(30.0));
        // nach dem Entzerren ist kaum noch dunkler Boden zu sehen
        Mat grau = new Mat();
        Imgproc.cvtColor(entzerrt, grau, Imgproc.COLOR_BGR2GRAY);
        assertThat(Core.mean(grau).val[0]).isGreaterThan(150);
    }

    @Test
    void ohne_erkennbares_blatt_bleibt_das_ganze_bild() {
        Mat flaeche = new Mat(1000, 800, CvType.CV_8UC3, new Scalar(230, 230, 230));
        Imgproc.putText(flaeche, "Nur Text, kein Rand", new Point(50, 500), Imgproc.FONT_HERSHEY_SIMPLEX, 1.5, new Scalar(0, 0, 0), 3);
        Path p = ordner.resolve("scan.png");
        Imgcodecs.imwrite(p.toString(), flaeche);

        var ergebnis = bilder.entzerren(p, ordner.resolve("ziel.png"));
        assertThat(ergebnis.eckenGefunden()).isFalse();
        assertThat(lesen(ergebnis.bild()).size()).isEqualTo(new Size(800, 1000));
    }

    @Test
    void unscharfes_foto_ist_messbar_weniger_scharf() {
        Path scharf = foto("scharf.png");
        Mat weich = lesen(scharf);
        Imgproc.GaussianBlur(weich, weich, new Size(21, 21), 8);
        Path unscharf = ordner.resolve("unscharf.png");
        Imgcodecs.imwrite(unscharf.toString(), weich);

        assertThat(bilder.messen(unscharf).schaerfe()).isLessThan(bilder.messen(scharf).schaerfe() / 5);
    }

    @Test
    void dunkles_foto_hat_geringe_helligkeit() {
        Mat dunkel = new Mat(1000, 800, CvType.CV_8UC3, new Scalar(40, 40, 40));
        Path p = ordner.resolve("dunkel.png");
        Imgcodecs.imwrite(p.toString(), dunkel);
        assertThat(bilder.messen(p).helligkeit()).isCloseTo(40, within(1.0));
    }

    @Test
    void drehen_um_90_grad_tauscht_breite_und_hoehe() {
        Mat quer = new Mat(400, 1000, CvType.CV_8UC1, new Scalar(255));
        Path p = ordner.resolve("quer.png");
        Imgcodecs.imwrite(p.toString(), quer);
        Mat gedreht = lesen(bilder.drehen(p, 90, ordner.resolve("hoch.png")));
        assertThat(gedreht.size()).isEqualTo(new Size(400, 1000));
    }

    @Test
    void varianten_fuer_die_ocr_in_a4_aufloesung() {
        var varianten = bilder.varianten(foto("seite.png"), ordner, "s1");

        assertThat(varianten.liste()).extracting("name").containsExactly("normalisiert", "sw", "kontrast");
        assertThat(varianten.anzeige()).isEqualTo(varianten.liste().getFirst().bild());
        for (var v : varianten.liste()) {
            assertThat(lesen(v.bild()).cols()).isEqualTo(OpenCvBildbearbeitung.OCR_BREITE);
        }
        // Schwarz-weiß enthält nur reines Schwarz und Weiß
        Mat sw = lesen(varianten.liste().get(1).bild());
        Mat grau = new Mat();
        Core.inRange(sw, new Scalar(1), new Scalar(254), grau);
        assertThat(Core.countNonZero(grau)).isZero();
    }

    @Test
    void schatten_wird_herausgerechnet() {
        // linke Hälfte im Schatten: Papier grau statt weiß
        Mat bild = new Mat(1200, 1000, CvType.CV_8UC1, new Scalar(230));
        Imgproc.rectangle(bild, new Point(0, 0), new Point(499, 1199), new Scalar(110), -1);
        Path p = ordner.resolve("schatten.png");
        Imgcodecs.imwrite(p.toString(), bild);

        Mat normalisiert = lesen(bilder.varianten(p, ordner, "s").anzeige());
        double links = Core.mean(normalisiert.submat(100, 1100, 100, 400)).val[0];
        double rechts = Core.mean(normalisiert.submat(100, 1100, 1300, 2300)).val[0];
        assertThat(Math.abs(links - rechts)).as("Helligkeitsunterschied nach Normalisierung").isLessThan(15);
    }

    @Test
    void jpg_wird_auf_hoechstbreite_verkleinert() {
        Path ziel = ordner.resolve("vorschau.jpg");
        bilder.jpg(foto("gross.png"), ziel, 400);
        assertThat(lesen(ziel).cols()).isEqualTo(400);
    }
}
