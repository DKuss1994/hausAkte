package de.hausakte.buchhaltung.adapter;

import de.hausakte.buchhaltung.application.Buchhaltung;
import de.hausakte.buchhaltung.domain.Kategorie;
import de.hausakte.buchhaltung.domain.Rechnung;
import de.hausakte.identity.Personen;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Buchhaltung: Journal (EÜR), offene Belege, Rechnungen schreiben, Einstellungen. */
@Controller
class BuchhaltungController {

    private final Buchhaltung buchhaltung;
    private final Personen personen;

    BuchhaltungController(Buchhaltung buchhaltung, Personen personen) {
        this.buchhaltung = buchhaltung;
        this.personen = personen;
    }

    // ---------- Journal ----------

    @GetMapping("/buchhaltung")
    String journal(@RequestParam(required = false) Integer jahr, Model model) {
        int j = jahr != null ? jahr : LocalDate.now().getYear();
        model.addAttribute("jahr", j);
        model.addAttribute("u", buchhaltung.uebersicht(j));
        model.addAttribute("belege", buchhaltung.daten().offeneBelege());
        model.addAttribute("kategorien", Kategorie.values());
        model.addAttribute("ausgaben", Arrays.stream(Kategorie.values()).filter(k -> !k.einnahme).toList());
        model.addAttribute("firma", buchhaltung.daten().firma());
        model.addAttribute("heute", LocalDate.now());
        model.addAttribute("fmt", new Format());
        return "buchhaltung";
    }

    @PostMapping("/buchhaltung/buchen")
    String buchen(@RequestParam LocalDate datum, @RequestParam Kategorie kategorie, @RequestParam String betrag,
                  @RequestParam String beschreibung, @RequestParam(required = false) UUID beleg, Principal wer, RedirectAttributes weiter) {
        return ausfuehren(weiter, "/buchhaltung?jahr=" + datum.getYear(), () -> {
            buchhaltung.buchen(datum, kategorie, cent(betrag), beschreibung, beleg, wer.getName());
            return "Gebucht.";
        });
    }

    @PostMapping("/buchhaltung/buchungen/{id}/storno")
    String buchungStorno(@PathVariable UUID id, @RequestParam int jahr, Principal wer, RedirectAttributes weiter) {
        return ausfuehren(weiter, "/buchhaltung?jahr=" + jahr, () -> {
            buchhaltung.buchungStornieren(id, wer.getName());
            return "Storniert – eine Gegenbuchung wurde angelegt.";
        });
    }

    @GetMapping("/buchhaltung/{jahr}.csv")
    ResponseEntity<byte[]> csv(@PathVariable int jahr) {
        var u = buchhaltung.uebersicht(jahr);
        var sb = new StringBuilder("﻿Datum;Art;Kategorie;Betrag;Beschreibung;Storno zu\n");
        var df = DateTimeFormatter.ofPattern("dd.MM.yyyy");
        for (var b : u.buchungen()) {
            sb.append(df.format(b.datum())).append(';').append(b.kategorie().einnahme ? "Einnahme" : "Ausgabe").append(';')
                    .append(b.kategorie().name).append(';').append(new Format().zahl(b.cent())).append(';')
                    .append(b.beschreibung().replace(';', ',').replace('\n', ' ')).append(';')
                    .append(b.stornoZu() == null ? "" : b.stornoZu()).append('\n');
        }
        sb.append(";;Gewinn;").append(new Format().zahl(u.gewinn())).append(";;\n");
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("EUER-" + jahr + ".csv").build().toString())
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ---------- Rechnungen ----------

    @GetMapping("/buchhaltung/rechnungen")
    String rechnungen(@RequestParam(required = false) Integer jahr, Model model) {
        int j = jahr != null ? jahr : LocalDate.now().getYear();
        model.addAttribute("jahr", j);
        model.addAttribute("rechnungen", buchhaltung.daten().rechnungen(j));
        model.addAttribute("fmt", new Format());
        return "rechnungen";
    }

    @GetMapping("/buchhaltung/rechnungen/neu")
    String neu(Model model) {
        model.addAttribute("r", null);
        return rechnungsSeite(model, null);
    }

    @GetMapping("/buchhaltung/rechnungen/{id}")
    String rechnung(@PathVariable UUID id, Model model) {
        var r = buchhaltung.daten().rechnung(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return rechnungsSeite(model, r);
    }

    private String rechnungsSeite(Model model, Rechnung r) {
        model.addAttribute("r", r);
        model.addAttribute("kunden", buchhaltung.daten().kunden());
        var zeilen = new ArrayList<Rechnung.Position>(r == null ? List.of() : r.positionen());
        if (r == null || r.status() == Rechnung.Status.ENTWURF) {
            for (int i = 0; i < 3; i++) zeilen.add(new Rechnung.Position(0, "", BigDecimal.ONE, "", 0));
        }
        model.addAttribute("zeilen", zeilen);
        model.addAttribute("firma", buchhaltung.daten().firma().angaben());
        model.addAttribute("fehlt", r == null ? List.of() : r.fehlendeAngaben(buchhaltung.daten().firma().angaben()));
        model.addAttribute("heute", LocalDate.now());
        model.addAttribute("fmt", new Format());
        return "rechnung";
    }

    @PostMapping("/buchhaltung/rechnungen")
    String speichern(@RequestParam(required = false) UUID id, @RequestParam(required = false) UUID kunde,
                     @RequestParam(defaultValue = "") String neuerKunde, @RequestParam(defaultValue = "") String neuerKundeAnschrift,
                     @RequestParam(defaultValue = "") String leistungszeitraum, @RequestParam Map<String, String> formular,
                     @RequestParam(defaultValue = "speichern") String aktion, RedirectAttributes weiter) {
        UUID[] gespeichert = {id};
        String ziel = ausfuehren(weiter, null, () -> {
            UUID k = kunde;
            if (!neuerKunde.isBlank()) k = buchhaltung.kundeAnlegen(neuerKunde, neuerKundeAnschrift, null);
            if (k == null) throw new IllegalArgumentException("Bitte einen Kunden wählen oder neu anlegen.");
            var positionen = positionen(formular);
            if (id == null) gespeichert[0] = buchhaltung.entwurf(k, leistungszeitraum, positionen);
            else buchhaltung.entwurfAendern(id, k, leistungszeitraum, positionen);
            if ("stellen".equals(aktion)) return "Rechnung " + buchhaltung.stellen(gespeichert[0]) + " gestellt und im Archiv abgelegt.";
            return "Entwurf gespeichert.";
        });
        return gespeichert[0] == null ? "redirect:/buchhaltung/rechnungen/neu" : "redirect:/buchhaltung/rechnungen/" + gespeichert[0];
    }

    @PostMapping("/buchhaltung/rechnungen/{id}/loeschen")
    String loeschen(@PathVariable UUID id, RedirectAttributes weiter) {
        ausfuehren(weiter, null, () -> {
            buchhaltung.entwurfLoeschen(id);
            return "Entwurf gelöscht.";
        });
        return "redirect:/buchhaltung/rechnungen";
    }

    @PostMapping("/buchhaltung/rechnungen/{id}/bezahlt")
    String bezahlt(@PathVariable UUID id, @RequestParam LocalDate am, Principal wer, RedirectAttributes weiter) {
        return ausfuehren(weiter, "/buchhaltung/rechnungen/" + id, () -> {
            buchhaltung.bezahlt(id, am, wer.getName());
            return "Als bezahlt gebucht (Einnahme am " + am.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + ").";
        });
    }

    @PostMapping("/buchhaltung/rechnungen/{id}/storno")
    String storno(@PathVariable UUID id, Principal wer, RedirectAttributes weiter) {
        return ausfuehren(weiter, "/buchhaltung/rechnungen/" + id, () -> "Stornorechnung " + buchhaltung.stornieren(id, wer.getName()) + " erstellt.");
    }

    // ---------- Einstellungen ----------

    @GetMapping("/buchhaltung/einstellungen")
    String einstellungen(Model model) {
        model.addAttribute("f", buchhaltung.daten().firma());
        model.addAttribute("personen", personen.alle().stream().filter(p -> !p.haushalt()).toList());
        return "buchhaltung-einstellungen";
    }

    @PostMapping("/buchhaltung/einstellungen")
    String einstellungenSpeichern(@RequestParam Map<String, String> f, RedirectAttributes weiter) {
        String inhaber = f.getOrDefault("inhaber", "");
        buchhaltung.daten().firmaSpeichern(new Buchhaltung.Firma(new Rechnung.Firma(f.getOrDefault("name", "").strip(),
                f.getOrDefault("anschrift", "").strip(), f.getOrDefault("steuernummer", "").strip(), f.getOrDefault("email", "").strip(),
                f.getOrDefault("iban", "").replace(" ", "").toUpperCase(Locale.ROOT), f.getOrDefault("bic", "").strip(),
                f.getOrDefault("bank", "").strip(), f.containsKey("kleinunternehmer")), inhaber.isBlank() ? null : UUID.fromString(inhaber)));
        weiter.addFlashAttribute("meldung", "Gespeichert.");
        return "redirect:/buchhaltung/einstellungen";
    }

    // ---------- Hilfen ----------

    private static String ausfuehren(RedirectAttributes weiter, String ziel, Supplier<String> aktion) {
        try {
            weiter.addFlashAttribute("meldung", aktion.get());
        } catch (IllegalArgumentException e) {
            weiter.addFlashAttribute("fehler", e.getMessage());
        }
        return ziel == null ? null : "redirect:" + ziel;
    }

    static List<Rechnung.Position> positionen(Map<String, String> formular) {
        var liste = new ArrayList<Rechnung.Position>();
        for (int i = 0; i < 50; i++) {
            String b = formular.get("beschreibung" + i);
            if (b == null) continue;
            String preis = formular.getOrDefault("preis" + i, "");
            if (b.isBlank() && preis.isBlank()) continue;
            String menge = formular.getOrDefault("menge" + i, "1").replace(".", "").replace(",", ".");
            BigDecimal m;
            try {
                m = new BigDecimal(menge.isBlank() ? "1" : menge.strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("„" + formular.get("menge" + i) + "“ ist keine Menge.");
            }
            liste.add(new Rechnung.Position(0, b, m, formular.getOrDefault("einheit" + i, ""), preis.isBlank() ? 0 : cent(preis)));
        }
        return liste;
    }

    static long cent(String text) {
        String t = text.strip().replace("€", "").replace(" ", "");
        if (t.contains(",")) t = t.replace(".", "").replace(",", ".");
        try {
            return new BigDecimal(t).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("„" + text + "“ ist kein Betrag.");
        }
    }

    /** Formatierung für Seiten und PDF. */
    static class Format {
        public String euro(long cent) {
            return zahl(cent) + " €";
        }

        public String zahl(long cent) {
            var f = NumberFormat.getNumberInstance(Locale.GERMANY);
            f.setMinimumFractionDigits(2);
            f.setMaximumFractionDigits(2);
            return f.format(cent / 100.0);
        }

        public String eingabe(long cent) {
            return cent == 0 ? "" : zahl(cent);
        }

        public String menge(BigDecimal m) {
            var f = NumberFormat.getNumberInstance(Locale.GERMANY);
            f.setMaximumFractionDigits(2);
            return f.format(m);
        }

        public String datum(LocalDate d) {
            return d == null ? "" : d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        }
    }
}
