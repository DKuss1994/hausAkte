package de.hausakte.dienstplan.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.application.DienstplanAuswertung;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.dienstplan.domain.Dienstplan;
import de.hausakte.dienstplan.domain.DienstplanCsv;
import de.hausakte.dienstplan.domain.DienstplanIcs;
import de.hausakte.dienstplan.domain.DienstplanZeile;
import de.hausakte.dienstplan.domain.Feld;
import de.hausakte.dienstplan.domain.Korrektur;
import de.hausakte.dienstplan.domain.UngueltigeEingabe;
import de.hausakte.dienstplan.domain.Wochentag;
import de.hausakte.dienstplan.domain.Zeitangaben;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.Personen;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import org.springframework.beans.factory.annotation.Value;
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

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Controller
class DienstplanController {

    record Zeile(String datum, String tag, String dienst, String beginn, String ende, String stunden, String pause,
                 String auftrag, String bemerkung, boolean ganztags, boolean unsicherDatum, boolean unsicherZeit,
                 boolean unsicherStunden, boolean unsicherDienst, boolean unsicher, boolean korrigiert, boolean hatBild) {
    }

    record Uebersicht(String id, String monat, String person, boolean sicher) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.");
    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATEI = DateTimeFormatter.ofPattern("yyyy-MM");

    private final DienstplanRepository plaene;
    private final Ablage ablage;
    private final Personen personen;
    private final Warteschlange warteschlange;
    private final Path daten;
    private final Clock uhr = Clock.systemUTC();

    DienstplanController(DienstplanRepository plaene, Ablage ablage, Personen personen, Warteschlange warteschlange,
                         @Value("${hausakte.daten.verzeichnis}") Path daten) {
        this.plaene = plaene;
        this.ablage = ablage;
        this.personen = personen;
        this.warteschlange = warteschlange;
        this.daten = daten.toAbsolutePath().normalize();
    }

    @GetMapping("/dienstplaene")
    String liste(Model model) {
        model.addAttribute("plaene", plaene.alle().stream().map(e -> {
            var dokument = ablage.finde(e.dokument());
            return new Uebersicht(e.dokument().toString(), monat(e.von()), dokument.map(this::personVon).orElse(""), e.sicher());
        }).toList());
        return "dienstplaene";
    }

    @GetMapping("/dienstplan/{id}")
    String ansicht(@PathVariable String id, Model model) {
        DokumentDetail dokument = dokument(id);
        model.addAttribute("dokumentId", id);
        model.addAttribute("titel", dokument.titel());
        var plan = plaene.finde(dokument.id());
        if (plan.isEmpty()) {
            model.addAttribute("ausgewertet", false);
            return "dienstplan";
        }
        Dienstplan p = plan.get();
        model.addAttribute("ausgewertet", true);
        model.addAttribute("monat", monat(p.von()));
        model.addAttribute("person", personVon(dokument));
        model.addAttribute("sicher", p.istSicher());
        model.addAttribute("vorlaeufig", p.kopf().vorlaeufig());
        model.addAttribute("hinweise", p.hinweise());
        model.addAttribute("summe", Zeitangaben.hhmm(p.summeMinuten()));
        model.addAttribute("sollSumme", p.kopf().gesamtzeitMinuten() == null ? null : Zeitangaben.hhmm(p.kopf().gesamtzeitMinuten()));
        model.addAttribute("dienste", p.zeilen().stream().filter(DienstplanZeile::istDienst).count());
        model.addAttribute("sollDienste", p.kopf().arbeitstage());
        model.addAttribute("anzahlUnsicher", p.zeilen().stream().filter(z -> !z.unsicher().isEmpty()).count());
        model.addAttribute("zeilen", p.zeilen().stream().map(DienstplanController::zeile).toList());
        return "dienstplan";
    }

    @PostMapping("/dienstplan/{id}/auswerten")
    String auswerten(@PathVariable String id, RedirectAttributes weiter) {
        warteschlange.einreihen(DienstplanAuswertung.SCHRITT, dokument(id).id().wert(), Prioritaet.NEU);
        weiter.addFlashAttribute("meldung", "Die Auswertung läuft im Hintergrund – das dauert ein paar Minuten.");
        return "redirect:/dienstplan/" + id;
    }

    /** Übernimmt geänderte und als „passt“ bestätigte Zeilen aus der Prüfansicht. */
    @PostMapping("/dienstplan/{id}")
    String speichern(@PathVariable String id, @RequestParam Map<String, String> werte, RedirectAttributes weiter) {
        DokumentDetail dokument = dokument(id);
        Dienstplan plan = plaene.finde(dokument.id()).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var fehler = new ArrayList<String>();
        int geaendert = 0;
        for (DienstplanZeile z : plan.zeilen()) {
            if (z.datum() == null) continue;
            String k = z.datum().toString();
            if (!werte.containsKey("dienst_" + k)) continue;
            var korrektur = new Korrektur(werte.get("dienst_" + k), werte.getOrDefault("beginn_" + k, ""),
                    werte.getOrDefault("ende_" + k, ""), werte.getOrDefault("stunden_" + k, ""), werte.getOrDefault("bemerkung_" + k, ""));
            boolean bestaetigt = werte.containsKey("ok_" + k);
            if (!bestaetigt && unveraendert(z, korrektur)) continue;
            try {
                plan = plan.korrigieren(z.datum(), korrektur);
                geaendert++;
            } catch (UngueltigeEingabe e) {
                fehler.add(TAG.format(z.datum()) + ": " + e.getMessage());
            }
        }
        plaene.speichern(dokument.id(), plan);
        if (!fehler.isEmpty()) weiter.addFlashAttribute("fehler", String.join(" ", fehler));
        else weiter.addFlashAttribute("meldung", geaendert == 0 ? "Keine Änderungen." : geaendert + " Zeile(n) gespeichert.");
        return "redirect:/dienstplan/" + id;
    }

    @GetMapping("/dienstplan/{id}/csv")
    ResponseEntity<byte[]> csv(@PathVariable String id) {
        DokumentDetail dokument = dokument(id);
        Dienstplan plan = plan(dokument);
        byte[] inhalt = DienstplanCsv.datei(plan, personVon(dokument));
        return download(inhalt, dateiname(plan, "csv"), MediaType.parseMediaType("text/csv; charset=UTF-8"));
    }

    @GetMapping("/dienstplan/{id}/ics")
    ResponseEntity<byte[]> ics(@PathVariable String id) {
        DokumentDetail dokument = dokument(id);
        Dienstplan plan = plan(dokument);
        String person = personVon(dokument);
        String vorname = person.isBlank() ? "dienst" : person.split(" ")[0];
        byte[] inhalt = DienstplanIcs.text(plan, kuerzel(vorname), "Dienstplan " + vorname, uhr.instant())
                .getBytes(StandardCharsets.UTF_8);
        return download(inhalt, dateiname(plan, "ics"), MediaType.parseMediaType("text/calendar; charset=UTF-8"));
    }

    /** Ausschnitt des Seitenfotos für eine Zeile – damit man in der Prüfansicht direkt vergleichen kann. */
    @GetMapping("/dienstplan/{id}/zeile/{datum}.jpg")
    ResponseEntity<byte[]> zeilenbild(@PathVariable String id, @PathVariable String datum) {
        DokumentDetail dokument = dokument(id);
        DienstplanZeile z = plan(dokument).zeile(LocalDate.parse(datum));
        if (z.zellen() == null || z.zellen().zeile() == null) throw new ResponseStatusException(NOT_FOUND);
        Path seitenbild = daten.resolve("seiten/" + dokument.id() + "/" + z.zellen().seite() + ".jpg").normalize();
        try {
            BufferedImage seite = ImageIO.read(seitenbild.toFile());
            if (seite == null) throw new ResponseStatusException(NOT_FOUND);
            var b = z.zellen().zeile();
            int oben = Math.max(0, b.oben() - 14);
            int hoehe = Math.min(seite.getHeight() - oben, (int) (b.hoehe() * 2.6) + 28);
            BufferedImage ausschnitt = seite.getSubimage(0, oben, seite.getWidth(), hoehe);
            int breite = Math.min(1400, ausschnitt.getWidth());
            int neueHoehe = (int) Math.round(ausschnitt.getHeight() * (double) breite / ausschnitt.getWidth());
            BufferedImage klein = new BufferedImage(breite, neueHoehe, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = klein.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(ausschnitt, 0, 0, breite, neueHoehe, null);
            g.dispose();
            var aus = new ByteArrayOutputStream();
            ImageIO.write(klein, "jpg", aus);
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(aus.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------------------------------------- Hilfen

    private ResponseEntity<byte[]> download(byte[] inhalt, String dateiname, MediaType typ) {
        try {
            Path exporte = Files.createDirectories(daten.resolve("exports"));
            Files.write(exporte.resolve(dateiname), inhalt); // Kopie in /data/exports
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ResponseEntity.ok().contentType(typ)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(dateiname, StandardCharsets.UTF_8).build().toString())
                .body(inhalt);
    }

    private static String dateiname(Dienstplan plan, String endung) {
        return "Dienstplan-" + (plan.von() == null ? "unbekannt" : DATEI.format(plan.von())) + "." + endung;
    }

    private static boolean unveraendert(DienstplanZeile z, Korrektur k) {
        return Objects.equals(leer(z.dienst()), leer(k.dienst()))
                && Objects.equals(z.beginn() == null ? "" : UHR.format(z.beginn()), k.beginn().strip())
                && Objects.equals(z.ende() == null ? "" : UHR.format(z.ende()), k.ende().strip())
                && Objects.equals(z.stundenMin() == null ? "" : Zeitangaben.hhmm(z.stundenMin()), k.stunden().strip())
                && Objects.equals(leer(z.bemerkung()), leer(k.bemerkung()));
    }

    private static String leer(String s) {
        return s == null ? "" : s.strip();
    }

    private static Zeile zeile(DienstplanZeile z) {
        var u = z.unsicher();
        String auftrag = Stream.of(z.auftrag(), z.taetigkeit()).filter(Objects::nonNull).collect(Collectors.joining(" · "));
        return new Zeile(z.datum() == null ? "" : z.datum().toString(),
                z.datum() == null ? "?" : Wochentag.von(z.datum().getDayOfWeek()).kurz() + " " + TAG.format(z.datum()),
                leer(z.dienst()), z.beginn() == null ? "" : UHR.format(z.beginn()), z.ende() == null ? "" : UHR.format(z.ende()),
                z.stundenMin() == null ? "" : Zeitangaben.hhmm(z.stundenMin()),
                z.pauseMin() == null ? "" : String.valueOf(z.pauseMin()), auftrag, leer(z.bemerkung()), !z.istDienst(),
                u.contains(Feld.DATUM), u.contains(Feld.ZEIT), u.contains(Feld.STUNDEN), u.contains(Feld.DIENST), !u.isEmpty(),
                z.korrigiert(), z.zellen() != null && z.zellen().zeile() != null);
    }

    private String personVon(DokumentDetail dokument) {
        var namen = personen.alle().stream().collect(Collectors.toMap(PersonAnsicht::id, PersonAnsicht::name));
        String zugeordnet = dokument.personen().stream().map(namen::get).filter(Objects::nonNull).sorted()
                .collect(Collectors.joining(", "));
        if (!zugeordnet.isBlank()) return zugeordnet;
        return plaene.finde(dokument.id()).map(p -> DienstplanAuswertung.anzeigename(p.kopf().name())).orElse("");
    }

    static String kuerzel(String vorname) {
        String ohneAkzente = Normalizer.normalize(vorname.replace("ß", "ss"), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String k = ohneAkzente.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return k.isEmpty() ? "dienst" : k;
    }

    private static String monat(LocalDate von) {
        if (von == null) return "Zeitraum unbekannt";
        return von.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN) + " " + von.getYear();
    }

    private DokumentDetail dokument(String id) {
        try {
            return ablage.finde(DokumentId.aus(id)).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(NOT_FOUND);
        }
    }

    private Dienstplan plan(DokumentDetail dokument) {
        return plaene.finde(dokument.id()).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }
}
