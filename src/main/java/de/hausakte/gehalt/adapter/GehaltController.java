package de.hausakte.gehalt.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.Dienstplaene;
import de.hausakte.gehalt.application.GehaltRepository;
import de.hausakte.gehalt.domain.Abgleich;
import de.hausakte.gehalt.domain.Abrechnung;
import de.hausakte.gehalt.domain.Geldbetrag;
import de.hausakte.gehalt.domain.Position;
import de.hausakte.gehalt.domain.Schichtdaten;
import de.hausakte.gehalt.domain.Tarif;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Monatsübersicht der Gehaltsabrechnungen, CSV-Export und Detail mit Prüfung und Abgleich zum Dienstplan. */
@Controller
class GehaltController {

    record Zeile(String id, String monat, String arbeitgeber, String brutto, String netto, String auszahlung, boolean sicher) {
    }

    record PositionsZeile(String lohnart, String text, String stunden, String satz, String zuschlag, String betrag, boolean unsicher) {
    }

    private final GehaltRepository abrechnungen;
    private final Dienstplaene dienstplaene;
    private final de.hausakte.jobs.Warteschlange warteschlange;

    GehaltController(GehaltRepository abrechnungen, Dienstplaene dienstplaene, de.hausakte.jobs.Warteschlange warteschlange) {
        this.abrechnungen = abrechnungen;
        this.dienstplaene = dienstplaene;
        this.warteschlange = warteschlange;
    }

    /** Vom Papier abgelesene Werte übernehmen; ergänzt eine schon vorhandene Korrektur. */
    @org.springframework.web.bind.annotation.PostMapping("/gehalt/{id}/korrektur")
    String korrigieren(@PathVariable String id, @org.springframework.web.bind.annotation.RequestParam java.util.Map<String, String> felder,
                       org.springframework.web.servlet.mvc.support.RedirectAttributes weiter) {
        DokumentId dokument = DokumentId.aus(id);
        Abrechnung a = abrechnungen.finde(dokument).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        de.hausakte.gehalt.domain.Korrektur neu;
        try {
            neu = de.hausakte.gehalt.domain.Korrektur.ausFormular(felder);
        } catch (IllegalArgumentException e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
            return "redirect:/gehalt/" + id;
        }
        if (neu.istLeer()) {
            weiter.addFlashAttribute("fehler", "Es wurde nichts eingetragen.");
            return "redirect:/gehalt/" + id;
        }
        var bisher = abrechnungen.korrektur(dokument);
        var zusammen = bisher.map(b -> zusammenfuehren(b, neu)).orElse(neu);
        abrechnungen.korrekturSpeichern(dokument, zusammen);
        var ergebnis = a.korrigiert(zusammen, Tarif.NRW_SICHERHEIT);
        abrechnungen.speichern(dokument, ergebnis);
        weiter.addFlashAttribute("meldung", ergebnis.istSicher() ? "Übernommen – jetzt stimmt alles."
                : "Übernommen und neu nachgerechnet.");
        return "redirect:/gehalt/" + id;
    }

    @org.springframework.web.bind.annotation.PostMapping("/gehalt/{id}/korrektur/verwerfen")
    String verwerfen(@PathVariable String id, org.springframework.web.servlet.mvc.support.RedirectAttributes weiter) {
        DokumentId dokument = DokumentId.aus(id);
        abrechnungen.korrekturSpeichern(dokument, null);
        warteschlange.einreihen(de.hausakte.gehalt.application.GehaltAuswertung.SCHRITT, dokument.wert(), de.hausakte.jobs.Prioritaet.NEU);
        weiter.addFlashAttribute("meldung", "Korrekturen verworfen – die Abrechnung wird neu ausgelesen.");
        return "redirect:/gehalt/" + id;
    }

    static de.hausakte.gehalt.domain.Korrektur zusammenfuehren(de.hausakte.gehalt.domain.Korrektur alt, de.hausakte.gehalt.domain.Korrektur neu) {
        var stunden = new java.util.HashMap<>(alt.stunden());
        stunden.putAll(neu.stunden());
        var betraege = new java.util.HashMap<>(alt.betraege());
        betraege.putAll(neu.betraege());
        return new de.hausakte.gehalt.domain.Korrektur(neu.monat() != null ? neu.monat() : alt.monat(), stunden, betraege,
                neu.brutto() != null ? neu.brutto() : alt.brutto(), neu.summeAbzuege() != null ? neu.summeAbzuege() : alt.summeAbzuege(),
                neu.netto() != null ? neu.netto() : alt.netto(), neu.auszahlung() != null ? neu.auszahlung() : alt.auszahlung());
    }

    @GetMapping("/gehalt")
    String uebersicht(Model model) {
        var alle = abrechnungen.alle();
        model.addAttribute("zeilen", alle.stream().map(e -> zeile(e.dokument(), e.abrechnung())).toList());
        model.addAttribute("fehlend", fehlendeMonate(alle.stream().map(e -> e.abrechnung().monat()).filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new))));
        return "gehalt";
    }

    @GetMapping("/gehalt/{id}")
    String detail(@PathVariable String id, Model model) {
        DokumentId dokument = DokumentId.aus(id);
        Abrechnung a = abrechnungen.finde(dokument).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        model.addAttribute("a", zeile(dokument, a));
        model.addAttribute("befunde", a.befunde());
        model.addAttribute("hinweise", a.hinweise());
        model.addAttribute("positionen", a.positionen().stream().map(GehaltController::position).toList());
        model.addAttribute("abzuege", a.abzuege().entrySet().stream().map(x -> List.of(x.getKey(), x.getValue().anzeige())).toList());
        model.addAttribute("summeAbzuege", text(a.summeAbzuege()));
        model.addAttribute("korrigiert", abrechnungen.korrektur(dokument).isPresent());
        if (a.monat() != null) {
            var dienste = dienstplaene.dienste(a.monat()).stream()
                    .map(d -> new Schichtdaten(d.datum(), d.dienst(), d.beginn(), d.ende(), d.stundenMin())).toList();
            if (!dienste.isEmpty()) {
                model.addAttribute("abgleich", Abgleich.vergleiche(Tarif.NRW_SICHERHEIT.soll(dienste), a.ist(Tarif.NRW_SICHERHEIT)));
            }
        }
        return "gehaltsabrechnung";
    }

    @GetMapping("/gehalt/csv")
    ResponseEntity<byte[]> csv() {
        var sb = new StringBuilder("monat;arbeitgeber;brutto;netto;auszahlung;lohnsteuer;sozialabgaben;stunden;geprueft\r\n");
        for (var e : abrechnungen.alle()) {
            Abrechnung a = e.abrechnung();
            Geldbetrag sozial = a.abzuege().entrySet().stream().filter(x -> x.getKey().endsWith("Beitrag"))
                    .map(x -> x.getValue()).reduce(Geldbetrag.NULL, Geldbetrag::plus);
            var stunden = a.positionen().stream().filter(p -> p.zuschlagProzent() == null).map(Position::stunden)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            sb.append(String.join(";", monat(a.monat()), a.arbeitgeber() == null ? "" : a.arbeitgeber(), zahl(a.brutto()),
                    zahl(a.netto()), zahl(a.auszahlung()), zahl(a.abzuege().get("Lohnsteuer")), zahl(sozial),
                    stunden.toPlainString().replace('.', ','), a.istSicher() ? "ja" : "bitte prüfen")).append("\r\n");
        }
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] text = sb.toString().getBytes(StandardCharsets.UTF_8);
        byte[] alles = new byte[bom.length + text.length];
        System.arraycopy(bom, 0, alles, 0, 3);
        System.arraycopy(text, 0, alles, 3, text.length);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("Gehaltsabrechnungen.csv").build().toString())
                .body(alles);
    }

    /** Ältere Lücken lassen sich beim Arbeitgeber nicht mehr nachfordern – nur ab hier wird nach fehlenden Monaten gefragt. */
    static final YearMonth NACHFRAGEN_AB = YearMonth.of(2026, 1);

    static List<String> fehlendeMonate(Set<YearMonth> vorhanden) {
        var fehlend = new ArrayList<String>();
        if (vorhanden.isEmpty()) return fehlend;
        var sortiert = new TreeSet<>(vorhanden);
        YearMonth start = sortiert.first().isBefore(NACHFRAGEN_AB) ? NACHFRAGEN_AB : sortiert.first();
        for (YearMonth m = start; m.isBefore(sortiert.last()); m = m.plusMonths(1)) {
            if (!vorhanden.contains(m)) fehlend.add(monat(m));
        }
        return fehlend;
    }

    private static Zeile zeile(DokumentId id, Abrechnung a) {
        return new Zeile(id.toString(), monat(a.monat()), a.arbeitgeber() == null ? "?" : a.arbeitgeber(), text(a.brutto()),
                text(a.netto()), text(a.auszahlung()), a.istSicher());
    }

    private static PositionsZeile position(Position p) {
        return new PositionsZeile(p.lohnart(), p.text(), p.istPauschale() ? "" : p.stunden().toPlainString().replace('.', ','),
                p.istPauschale() ? "" : p.satz().anzeige(),
                p.zuschlagProzent() == null ? "" : p.zuschlagProzent() + " %", text(p.betrag()), p.unsicher());
    }

    private static String monat(YearMonth m) {
        return m == null ? "?" : "%02d.%d".formatted(m.getMonthValue(), m.getYear());
    }

    private static String text(Geldbetrag g) {
        return g == null ? "nicht lesbar" : g.anzeige();
    }

    private static String zahl(Geldbetrag g) {
        return g == null ? "" : g.anzeige().replace(" €", "").replace(".", "");
    }
}
