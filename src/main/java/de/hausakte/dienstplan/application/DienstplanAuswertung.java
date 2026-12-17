package de.hausakte.dienstplan.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.PersonZuordnung;
import de.hausakte.dienstplan.domain.Dienstnamen;
import de.hausakte.dienstplan.domain.Dienstplan;
import de.hausakte.dienstplan.domain.DienstplanZeile;
import de.hausakte.dienstplan.domain.Feld;
import de.hausakte.dienstplan.domain.KopfLeser;
import de.hausakte.dienstplan.domain.Korrektur;
import de.hausakte.dienstplan.domain.Rohtabelle;
import de.hausakte.dienstplan.domain.TabellenLeser;
import de.hausakte.dienstplan.domain.Zeitangaben;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.processing.Bereich;
import de.hausakte.processing.OcrSeiten;
import de.hausakte.processing.Seite;
import de.hausakte.processing.Zellenleser;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Wertet einen Dienstplan aus: Tabelle lesen, prüfen, unsichere Zellen mehrfach nachlesen (Mehrheit entscheidet),
 * bei falscher Summe alle Stunden nachlesen. Was danach nicht nachweislich stimmt, bleibt markiert.
 */
public class DienstplanAuswertung implements JobBearbeiter {

    public static final String SCHRITT = "DIENSTPLAN";
    static final String ZIFFERN_ZEIT = "0123456789:.-";
    static final String ZIFFERN_STUNDEN = "0123456789:.,";
    static final int RAND = 8;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final Dokumentquelle dokumente;
    private final OcrSeiten ocr;
    private final Zellenleser zellenleser;
    private final DienstplanRepository plaene;
    private final PersonenListe personen;
    private final PersonZuordnung zuordnung;
    private final Dienstnamen dienstnamen;

    public DienstplanAuswertung(Dokumentquelle dokumente, OcrSeiten ocr, Zellenleser zellenleser, DienstplanRepository plaene,
                                PersonenListe personen, PersonZuordnung zuordnung, Dienstnamen dienstnamen) {
        this.dokumente = dokumente;
        this.ocr = ocr;
        this.zellenleser = zellenleser;
        this.plaene = plaene;
        this.personen = personen;
        this.zuordnung = zuordnung;
        this.dienstnamen = dienstnamen;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        DokumentId id = new DokumentId(dokumentId);
        DokumentDetail dokument = dokumente.finde(id)
                .orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
        List<Seite> seiten = ocr.seiten(id);
        var kopf = KopfLeser.lies(dokument.text() == null ? "" : dokument.text());
        Rohtabelle tabelle = new Rohtabelle(List.of(), List.of());
        for (Seite s : seiten) tabelle = tabelle.plus(TabellenLeser.lies(s.nr(), s.woerter(), dienstnamen));
        int jahr = dokument.erfasstAm().atZone(ZoneId.of("Europe/Berlin")).getYear();

        Dienstplan plan = Dienstplan.auswerten(kopf, tabelle, jahr, dienstnamen);
        Map<Integer, String> bilder = seiten.stream().collect(Collectors.toMap(Seite::nr, Seite::bildPfad));
        plan = unsichereNachlesen(plan, bilder);
        plan = summePruefen(plan, bilder);
        plan = korrekturenUebernehmen(plan, plaene.finde(id));
        plaene.speichern(id, plan);

        if (kopf.name() != null) personZumNamen(kopf.name(), personen.alle()).ifPresent(p -> zuordnung.personVorschlagen(id, p));
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // Das Dokument selbst bleibt fertig verarbeitet; die Auswertung kann in der Oberfläche neu gestartet werden.
    }

    private Dienstplan unsichereNachlesen(Dienstplan plan, Map<Integer, String> bilder) {
        for (DienstplanZeile z : plan.zeilen()) {
            boolean betroffen = z.unsicher().contains(Feld.ZEIT) || z.unsicher().contains(Feld.STUNDEN);
            if (z.istDienst() && betroffen && z.datum() != null && z.zellen() != null) {
                plan = nachlesen(plan, z, bilder, true);
            }
        }
        return plan;
    }

    /** Stimmt die Summe nicht, alle Stunden nachlesen; lässt sich der Fehler nicht finden, alle Stunden markieren. */
    private Dienstplan summePruefen(Dienstplan plan, Map<Integer, String> bilder) {
        if (plan.summeStimmt()) return plan;
        for (DienstplanZeile z : plan.zeilen()) {
            if (z.istDienst() && !z.korrigiert() && z.datum() != null && z.zellen() != null) {
                plan = nachlesen(plan, z, bilder, false);
            }
        }
        if (plan.summeStimmt()) return plan;
        Set<LocalDate> tage = plan.zeilen().stream().filter(DienstplanZeile::istDienst).map(DienstplanZeile::datum)
                .collect(Collectors.toSet());
        return plan.stundenMarkieren(tage);
    }

    /**
     * Liest Zeit und Stunden einer Zeile nach. Übernommen wird nur eine Kombination, deren Werte jeweils die Mehrheit
     * der Lesungen haben (ohne Lesungen: der bisherige Wert) und die eine erlaubte Pause ergibt.
     */
    private Dienstplan nachlesen(Dienstplan plan, DienstplanZeile z, Map<Integer, String> bilder, boolean zeitAuch) {
        String bild = bilder.get(z.zellen().seite());
        if (bild == null) return plan;
        Optional<Zeitangaben.Spanne> gelesenZeit = zeitAuch && z.zellen().zeit() != null
                ? mehrheit(lesen(bild, z.zellen().zeit(), ZIFFERN_ZEIT), Zeitangaben::spanne) : Optional.empty();
        Optional<Integer> gelesenStunden = z.zellen().stunden() != null
                ? mehrheit(lesen(bild, z.zellen().stunden(), ZIFFERN_STUNDEN), Zeitangaben::dauerMinuten) : Optional.empty();
        if (gelesenZeit.isEmpty() && gelesenStunden.isEmpty()) return plan; // nichts bestätigt
        if (!zeitAuch && gelesenStunden.map(st -> st.equals(z.stundenMin())).orElse(true)) return plan; // keine Änderung

        var zeit = gelesenZeit.orElse(z.beginn() != null && z.ende() != null ? new Zeitangaben.Spanne(z.beginn(), z.ende()) : null);
        Integer stunden = gelesenStunden.orElse(z.stundenMin());
        if (zeit == null || stunden == null) return plan;
        var probe = new DienstplanZeile(z.datum(), z.wochentag(), z.art(), z.dienst(), zeit.von(), zeit.bis(), stunden,
                z.auftrag(), z.taetigkeit(), z.bemerkung(), Set.of(), false, z.zellen());
        if (probe.pauseMin() == null || !erlaubt(probe.pauseMin())) return plan;
        return plan.nachgelesen(z.datum(), zeit.von(), zeit.bis(), stunden);
    }

    private List<String> lesen(String bild, Bereich bereich, String erlaubt) {
        return zellenleser.lesen(bild, bereich.mitRand(RAND), erlaubt);
    }

    /** Wert, den mehr als die Hälfte der Lesungen ergibt. */
    static <T> Optional<T> mehrheit(List<String> lesungen, Function<String, Optional<T>> deuten) {
        if (lesungen.isEmpty()) return Optional.empty();
        Map<T, Integer> stimmen = new HashMap<>();
        for (String l : lesungen) deuten.apply(l.replaceAll("\\s", "")).ifPresent(w -> stimmen.merge(w, 1, Integer::sum));
        return stimmen.entrySet().stream().max(Map.Entry.comparingByValue())
                .filter(e -> e.getValue() * 2 > lesungen.size())
                .map(Map.Entry::getKey);
    }

    private static boolean erlaubt(int pause) {
        return Set.of(0, 30, 45, 60).contains(pause);
    }

    /** Korrekturen von Hand aus einer früheren Auswertung haben Vorrang vor einer erneuten OCR. */
    private static Dienstplan korrekturenUebernehmen(Dienstplan neu, Optional<Dienstplan> alt) {
        if (alt.isEmpty()) return neu;
        var vorhandeneTage = new HashSet<LocalDate>();
        neu.zeilen().forEach(z -> vorhandeneTage.add(z.datum()));
        for (DienstplanZeile z : alt.get().zeilen()) {
            if (!z.korrigiert() || !vorhandeneTage.contains(z.datum())) continue;
            neu = neu.korrigieren(z.datum(), new Korrektur(z.dienst() == null ? "" : z.dienst(),
                    z.beginn() == null ? "" : HHMM.format(z.beginn()), z.ende() == null ? "" : HHMM.format(z.ende()),
                    z.stundenMin() == null ? "" : Zeitangaben.hhmm(z.stundenMin()), z.bemerkung() == null ? "" : z.bemerkung()));
        }
        return neu;
    }

    /** „Mustermann, Daniel“ → Person „Daniel Mustermann“: alle Namensteile müssen vorkommen. */
    public static Optional<PersonId> personZumNamen(String name, List<PersonAnsicht> personen) {
        Set<String> teile = teile(name);
        return personen.stream().filter(p -> !p.haushalt() && teile(p.name()).containsAll(teile))
                .max(Comparator.comparingInt(p -> -p.name().length())).map(PersonAnsicht::id);
    }

    /** „Mustermann, Daniel“ → „Daniel Mustermann“. */
    public static String anzeigename(String name) {
        if (name == null) return "";
        int komma = name.indexOf(',');
        return komma < 0 ? name.strip() : (name.substring(komma + 1).strip() + " " + name.substring(0, komma).strip()).strip();
    }

    private static Set<String> teile(String name) {
        return Arrays.stream(name.toLowerCase(Locale.GERMAN).split("[,\\s]+")).filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
    }
}
