package de.hausakte.dienstplan;

import de.hausakte.Werkzeuge;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.dienstplan.application.DienstplanAuswertung;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.dienstplan.domain.Dienstnamen;
import de.hausakte.dienstplan.domain.Dienstplan;
import de.hausakte.dienstplan.domain.DienstplanCsv;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.processing.OcrGoldenIT;
import de.hausakte.processing.Seite;
import de.hausakte.processing.Wort;
import de.hausakte.processing.adapter.HeifConvertWandler;
import de.hausakte.processing.adapter.OpenCvBildbearbeitung;
import de.hausakte.processing.adapter.OpenCvZellenleser;
import de.hausakte.processing.adapter.PopplerPdfWerkzeug;
import de.hausakte.processing.adapter.TesseractTexterkennung;
import de.hausakte.processing.application.DokumentVerarbeitung;
import de.hausakte.processing.application.SeitenErgebnis;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Golden-File-Suite: echte Dienstpläne (privat, testdata/private) von Foto bis CSV.
 * Kriterium: Jede Zeile ist entweder genau richtig oder als unsicher markiert – nie still falsch.
 */
class DienstplanGoldenIT {

    static final Dienstnamen NAMEN = new Dienstnamen(List.of("Nachtschicht 1", "Tagschicht 1", "Tagschicht 1 Wochenende",
            "Tagschicht 2 Früh", "Tagschicht 2 Spät", "Urlaub", "Freiwunsch - gesamt", "Freiwunsch - tags", "NORD Leitstelle",
            "NORD Leitstelle 2025"));

    @ParameterizedTest
    @ValueSource(strings = {"dienstplan-2026-12", "dienstplan-2026-02"})
    void echter_dienstplan_ist_richtig_oder_markiert(String fall) throws Exception {
        Path ordner = OcrGoldenIT.PRIVAT.resolve(fall);
        Assumptions.assumeTrue(Files.exists(ordner.resolve("erwartet.csv")), "Keine privaten Testdaten");

        // 1. Verarbeitung (Aufbereitung + OCR) wie in der App
        Path daten = Werkzeuge.ordner("golden-dp-" + fall);
        Path original = daten.resolve("originals/seite-1.jpg");
        Files.createDirectories(original.getParent());
        Files.copy(ordner.resolve("seite-1.jpg"), original, StandardCopyOption.REPLACE_EXISTING);
        var ablage = new OcrGoldenIT.EinDokument(new OriginalDatei(1, "seite-1.jpg", Dateiformat.JPG, Files.size(original),
                Pruefsumme.von(Files.readAllBytes(original)), "originals/seite-1.jpg"));
        var seitenErgebnisse = new ArrayList<SeitenErgebnis>();
        new DokumentVerarbeitung(ablage, ablage, new OpenCvBildbearbeitung(), new TesseractTexterkennung(Werkzeuge.AUSFUEHRER),
                new PopplerPdfWerkzeug(Werkzeuge.AUSFUEHRER), new HeifConvertWandler(Werkzeuge.AUSFUEHRER),
                (id, s) -> seitenErgebnisse.addAll(s), e -> { }, daten, List.of(3, 4, 6)).bearbeite(ablage.id.wert());

        var zeilenText = new StringBuilder();
        var woerter = seitenErgebnisse.getFirst().lesung().woerter();
        Wort vorher = null;
        for (Wort w : woerter) {
            if (vorher == null || w.zeile() != vorher.zeile() || w.block() != vorher.block() || w.absatz() != vorher.absatz()) {
                zeilenText.append("\n[%d/%d/%d y=%d] ".formatted(w.block(), w.absatz(), w.zeile(), w.oben()));
            }
            zeilenText.append(w.text()).append("(").append(Math.round(w.konfidenz())).append(") ");
            vorher = w;
        }
        Files.writeString(ordner.resolve("ocr-zeilen.txt"), zeilenText.toString());

        // 2. Dienstplan-Auswertung mit echtem Nachlesen
        var detail = new DokumentDetail(ablage.id, fall, "fertig", Instant.parse("2026-12-15T08:00:00Z"), "test", Set.of(),
                List.of(), ablage.ergebnis.text(), null, null, List.of(), null, null);
        var gespeichert = new ArrayList<Dienstplan>();
        new DienstplanAuswertung(id -> Optional.of(detail),
                id -> seitenErgebnisse.stream().map(s -> new Seite(s.nr(), s.bildPfad(), s.lesung().woerter())).toList(),
                new OpenCvZellenleser(daten, Werkzeuge.AUSFUEHRER),
                new DienstplanRepository() {
                    @Override public void speichern(DokumentId d, Dienstplan p) { gespeichert.add(p); }
                    @Override public Optional<Dienstplan> finde(DokumentId d) { return Optional.empty(); }
                    @Override public List<Eintrag> alle() { return List.of(); }
                },
                () -> List.of(new PersonAnsicht(PersonId.neu(), "Daniel Mustermann", false)), (d, p) -> { }, NAMEN)
                .bearbeite(ablage.id.wert());
        Dienstplan plan = gespeichert.getFirst();

        // 3. Vergleich mit der Erwartung
        Map<String, String> erwartet = zeilen(Files.readString(ordner.resolve("erwartet.csv")));
        String csv = DienstplanCsv.text(plan, "Daniel Mustermann");
        Files.writeString(ordner.resolve("dienstplan-ergebnis.csv"), csv);
        Map<String, String> ist = zeilen(csv);
        Map<String, Boolean> markiert = new LinkedHashMap<>();
        plan.zeilen().forEach(z -> markiert.put(z.datum() == null ? "" : "%02d.%02d.%d".formatted(z.datum().getDayOfMonth(),
                z.datum().getMonthValue(), z.datum().getYear()), !z.unsicher().isEmpty()));

        int richtig = 0, alsUnsicher = 0;
        var stillFalsch = new ArrayList<String>();
        var fehlend = new ArrayList<String>();
        for (var e : erwartet.entrySet()) {
            String gelesen = ist.get(e.getKey());
            if (gelesen == null) fehlend.add(e.getKey());
            else if (gelesen.equals(e.getValue())) richtig++;
            else if (markiert.getOrDefault(e.getKey(), false)) alsUnsicher++;
            else stillFalsch.add("erwartet: " + e.getValue() + "\n          gelesen:  " + gelesen);
        }
        for (var e : ist.entrySet()) {
            if (!erwartet.containsKey(e.getKey()) && !markiert.getOrDefault(e.getKey(), false)) stillFalsch.add("zusätzlich: " + e.getValue());
        }
        System.out.printf("%n=== %s: %d von %d Zeilen richtig, %d markiert, %d fehlen, %d still falsch; Plan %s; Hinweise: %s%n",
                fall, richtig, erwartet.size(), alsUnsicher, fehlend.size(), stillFalsch.size(),
                plan.istSicher() ? "SICHER" : "bitte prüfen", plan.hinweise());
        stillFalsch.forEach(s -> System.out.println("   STILL FALSCH " + s));

        assertThat(stillFalsch).as("Zeilen, die falsch sind, ohne markiert zu sein").isEmpty();
        if (!fehlend.isEmpty()) {
            assertThat(plan.istSicher()).as("Fehlen Zeilen (%s), darf der Plan nicht als sicher gelten", fehlend).isFalse();
        }
    }

    static Map<String, String> zeilen(String csv) {
        var map = new LinkedHashMap<String, String>();
        for (String z : csv.replace("\r", "").split("\n")) {
            if (z.isBlank() || z.startsWith("datum;")) continue;
            map.put(z.substring(0, z.indexOf(';')), z);
        }
        return map;
    }
}
