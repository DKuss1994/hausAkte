package de.hausakte.processing.adapter;

import de.hausakte.processing.application.Bildbearbeitung;
import de.hausakte.processing.application.Entzerrung;
import de.hausakte.processing.application.Variante;
import de.hausakte.processing.application.Varianten;
import de.hausakte.processing.domain.Messwerte;
import de.hausakte.processing.domain.Punkt;
import de.hausakte.processing.domain.Viereck;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfDouble;
import org.opencv.core.MatOfInt;
import org.opencv.core.MatOfPoint;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.CLAHE;
import org.opencv.imgproc.Imgproc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Bildaufbereitung mit OpenCV: Blatt finden und entzerren, drehen, Varianten für die OCR, Qualität messen. */
public class OpenCvBildbearbeitung implements Bildbearbeitung {

    static {
        nu.pattern.OpenCV.loadLocally();
    }

    /** Arbeitsbreite für Messung und Eckensuche – macht Messwerte unabhängig von der Kameraauflösung. */
    static final int MESSBREITE = 1000;
    /** Zielbreite für die OCR: A4 bei 300 dpi. */
    static final int OCR_BREITE = 2480;

    @Override
    public Messwerte messen(Path foto) {
        Mat grau = skaliertAufBreite(lesen(foto, Imgcodecs.IMREAD_GRAYSCALE), MESSBREITE);
        Mat laplace = new Mat();
        Imgproc.Laplacian(grau, laplace, CvType.CV_64F);
        MatOfDouble mittel = new MatOfDouble(), streuung = new MatOfDouble();
        Core.meanStdDev(laplace, mittel, streuung);
        double schaerfe = Math.pow(streuung.get(0, 0)[0], 2);
        Core.meanStdDev(grau, mittel, streuung);
        return new Messwerte(schaerfe, mittel.get(0, 0)[0], streuung.get(0, 0)[0]);
    }

    @Override
    public Entzerrung entzerren(Path foto, Path ziel) {
        Mat bild = lesen(foto, Imgcodecs.IMREAD_COLOR);
        double faktor = (double) MESSBREITE / bild.cols();
        Mat klein = skaliertAufBreite(bild, MESSBREITE);
        Optional<Viereck> blatt = blattFinden(klein);
        if (blatt.isEmpty()) {
            schreiben(ziel, bild);
            return new Entzerrung(ziel, false);
        }
        List<Punkt> ecken = blatt.get().ecken().stream().map(p -> new Punkt(p.x() / faktor, p.y() / faktor)).toList();
        Viereck v = Viereck.aus(ecken);
        MatOfPoint2f quelle = new MatOfPoint2f(v.ecken().stream().map(p -> new Point(p.x(), p.y())).toArray(Point[]::new));
        int b = v.zielBreite(), h = v.zielHoehe();
        MatOfPoint2f zielEcken = new MatOfPoint2f(new Point(0, 0), new Point(b - 1, 0), new Point(b - 1, h - 1), new Point(0, h - 1));
        Mat transformation = Imgproc.getPerspectiveTransform(quelle, zielEcken);
        Mat entzerrt = new Mat();
        Imgproc.warpPerspective(bild, entzerrt, transformation, new Size(b, h), Imgproc.INTER_CUBIC);
        schreiben(ziel, entzerrt);
        return new Entzerrung(ziel, true);
    }

    /** Zwei Verfahren (Kanten, Helligkeitsschwelle); das größte plausible Viereck gewinnt. */
    Optional<Viereck> blattFinden(Mat klein) {
        Mat grau = new Mat();
        Imgproc.cvtColor(klein, grau, Imgproc.COLOR_BGR2GRAY);
        Imgproc.GaussianBlur(grau, grau, new Size(5, 5), 0);

        Mat kanten = new Mat();
        Imgproc.Canny(grau, kanten, 50, 150);
        Imgproc.dilate(kanten, kanten, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(3, 3)), new Point(-1, -1), 2);

        Mat schwelle = new Mat();
        Imgproc.threshold(grau, schwelle, 0, 255, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU);

        var kandidaten = new ArrayList<Viereck>();
        for (Mat maske : List.of(kanten, schwelle)) {
            kandidaten.addAll(vierecke(maske, klein.cols(), klein.rows()));
        }
        return kandidaten.stream().max(Comparator.comparingDouble(OpenCvBildbearbeitung::flaeche));
    }

    private static List<Viereck> vierecke(Mat maske, int breite, int hoehe) {
        var konturen = new ArrayList<MatOfPoint>();
        Imgproc.findContours(maske.clone(), konturen, new Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);
        konturen.sort(Comparator.comparingDouble((MatOfPoint k) -> Imgproc.contourArea(k)).reversed());
        var ergebnis = new ArrayList<Viereck>();
        for (MatOfPoint kontur : konturen.subList(0, Math.min(5, konturen.size()))) {
            MatOfPoint2f k = new MatOfPoint2f(kontur.toArray());
            MatOfPoint2f naeherung = new MatOfPoint2f();
            Imgproc.approxPolyDP(k, naeherung, 0.02 * Imgproc.arcLength(k, true), true);
            Point[] p = naeherung.toArray();
            if (p.length != 4) continue;
            Viereck v = Viereck.aus(List.of(punkt(p[0]), punkt(p[1]), punkt(p[2]), punkt(p[3])));
            // Ein Viereck, das fast genau dem Bildrand entspricht, ist kein Blatt, sondern der Bildrand selbst
            if (v.istPlausibel(breite, hoehe) && flaeche(v) < 0.98 * breite * hoehe) ergebnis.add(v);
        }
        return ergebnis;
    }

    @Override
    public Path drehen(Path bild, int gradImUhrzeigersinn, Path ziel) {
        Mat quelle = lesen(bild, Imgcodecs.IMREAD_UNCHANGED);
        Mat gedreht = new Mat();
        switch (((gradImUhrzeigersinn % 360) + 360) % 360) {
            case 90 -> Core.rotate(quelle, gedreht, Core.ROTATE_90_CLOCKWISE);
            case 180 -> Core.rotate(quelle, gedreht, Core.ROTATE_180);
            case 270 -> Core.rotate(quelle, gedreht, Core.ROTATE_90_COUNTERCLOCKWISE);
            default -> gedreht = quelle;
        }
        schreiben(ziel, gedreht);
        return ziel;
    }

    @Override
    public Varianten varianten(Path bild, Path ordner, String praefix) {
        Mat grau = lesen(bild, Imgcodecs.IMREAD_GRAYSCALE);
        if (grau.cols() < OCR_BREITE) grau = skaliertAufBreite(grau, OCR_BREITE);

        // 1. Normalisiert: Hintergrund (Schatten, ungleichmäßiges Licht) herausrechnen → weißes Papier, dunkle Schrift
        Mat hintergrund = new Mat();
        Imgproc.dilate(grau, hintergrund, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(7, 7)));
        Imgproc.medianBlur(hintergrund, hintergrund, 21);
        Mat normalisiert = new Mat();
        Core.absdiff(grau, hintergrund, normalisiert);
        Core.bitwise_not(normalisiert, normalisiert);
        Core.normalize(normalisiert, normalisiert, 0, 255, Core.NORM_MINMAX);

        // 2. Schwarz-weiß: adaptive Schwelle auf dem normalisierten Bild
        Mat sw = new Mat();
        Imgproc.adaptiveThreshold(normalisiert, sw, 255, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 31, 15);

        // 3. Kontrast: lokale Kontrastanhebung (CLAHE) auf dem Graubild
        Mat kontrast = new Mat();
        CLAHE clahe = Imgproc.createCLAHE(2.0, new Size(8, 8));
        clahe.apply(grau, kontrast);

        var liste = List.of(
                new Variante("normalisiert", schreiben(ordner.resolve(praefix + "-normalisiert.png"), normalisiert)),
                new Variante("sw", schreiben(ordner.resolve(praefix + "-sw.png"), sw)),
                new Variante("kontrast", schreiben(ordner.resolve(praefix + "-kontrast.png"), kontrast)));
        return new Varianten(liste.getFirst().bild(), liste);
    }

    @Override
    public void jpg(Path quelle, Path ziel, int maxBreite) {
        Mat bild = lesen(quelle, Imgcodecs.IMREAD_COLOR);
        if (bild.cols() > maxBreite) bild = skaliertAufBreite(bild, maxBreite);
        if (!Imgcodecs.imwrite(ziel.toString(), bild, new MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 85))) {
            throw new WerkzeugFehler("Bild konnte nicht gespeichert werden: " + ziel);
        }
    }

    private static Mat lesen(Path datei, int modus) {
        Mat bild = Imgcodecs.imread(datei.toString(), modus);
        if (bild.empty()) throw new WerkzeugFehler("Bild konnte nicht gelesen werden: " + datei.getFileName());
        return bild;
    }

    private static Path schreiben(Path ziel, Mat bild) {
        if (!Imgcodecs.imwrite(ziel.toString(), bild)) {
            throw new WerkzeugFehler("Bild konnte nicht gespeichert werden: " + ziel);
        }
        return ziel;
    }

    private static Mat skaliertAufBreite(Mat bild, int breite) {
        Mat ziel = new Mat();
        double faktor = (double) breite / bild.cols();
        Imgproc.resize(bild, ziel, new Size(breite, Math.round(bild.rows() * faktor)), 0, 0,
                faktor < 1 ? Imgproc.INTER_AREA : Imgproc.INTER_CUBIC);
        return ziel;
    }

    private static Punkt punkt(Point p) {
        return new Punkt(p.x, p.y);
    }

    private static double flaeche(Viereck v) {
        var e = v.ecken();
        double s = 0;
        for (int i = 0; i < 4; i++) {
            Punkt a = e.get(i), b = e.get((i + 1) % 4);
            s += a.x() * b.y() - b.x() * a.y();
        }
        return Math.abs(s) / 2;
    }
}
