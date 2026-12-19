package de.hausakte.classification.application;

import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.classification.domain.ArtErgebnis;
import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.Dokumentdatum;
import de.hausakte.classification.domain.Entscheidung;
import de.hausakte.classification.domain.Erkennung;
import de.hausakte.classification.domain.Konfidenz;
import de.hausakte.classification.domain.PersonErkennung;
import de.hausakte.classification.domain.PersonMerkmale;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.profile.Dokumentart;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Erkennt Dokumentart, Person und Datum und sortiert ein – oder legt eine Rückfrage in die Klärungs-Inbox.
 * Lernt nur aus Bestätigungen von Hand (nie aus eigenen Vermutungen).
 */
public class DokumentErkennen implements JobBearbeiter {

    public static final String SCHRITT = "ERKENNUNG";
    /** Wer eine Frage „beantwortet“ hat, die sich durch neu Gelerntes von selbst erledigt hat. */
    public static final String NEU_GELERNT = "automatisch (neu gelernt)";
    private static final Pattern NUMMER = Pattern.compile(
            "(?i)(?:kunden|personal|pers|versicherten|versicherungs|mitglieds|vertrags|mandanten|referenz|steuer)[\\p{L}.-]*\\s*(?:nr\\.?|nummer|id)?\\s*:?\\s*([A-Z0-9][A-Z0-9]{2,19})");

    private final ErkennungsPorts ports;

    public DokumentErkennen(ErkennungsPorts ports) {
        this.ports = ports;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokumentId) {
        DokumentId id = new DokumentId(dokumentId);
        DokumentDetail d = dokument(id);
        if (d.art() != null) { // schon eingeordnet (z. B. von Hand) – nicht überschreiben
            ports.status().setzen(id, "FERTIG");
            return;
        }
        String text = d.text() == null ? "" : d.text();
        List<Dokumentart> arten = ports.arten().alle();
        List<PersonMerkmale> personen = merkmale();

        List<Lernbeispiel> beispiele = AusBeispielenLernen.ohne(ports.gedaechtnis().beispiele(), ports.gedaechtnis().allgemeineKennzeichen());
        ArtErgebnis art = artOhneSprachmodell(text, beispiele, arten);
        var hinweise = new ArrayList<String>();
        art = sprachmodellFragen(art, text, arten, hinweise);
        Entscheidung e = Erkennung.entscheide(art, AusBeispielenLernen.person(PersonErkennung.erkenne(text, personen), text, beispiele), arten, personen);
        LocalDate datum = Dokumentdatum.finde(text, erfasst(d)).orElse(null);
        Dokumentart dokumentart = arten.stream().filter(a -> a.schluessel().equals(e.art())).findFirst().orElse(null);

        if (e.stufe() == Konfidenz.Stufe.KLAEREN) {
            if (ports.klaerungen().offeneFuer(id).isEmpty()) {
                var gruende = new ArrayList<>(e.gruende());
                gruende.addAll(hinweise);
                ports.klaerungen().speichern(new Klaerung(UUID.randomUUID(), id, e.frage(), e.vorschlaege(), gruende, null, Instant.now()));
            }
            ports.status().setzen(id, "KLAERUNG_NOETIG");
            return;
        }
        ports.klaerungen().offeneFuer(id).ifPresent(k -> // hat sich durch neu Gelerntes erledigt
                ports.klaerungen().speichern(k.beantwortet(new Klaerung.Antwort(e.art(), e.hauptperson(), NEU_GELERNT, Instant.now()))));
        if (dokumentart != null && dokumentart.kannWeg()) {
            ports.einsortierung().alsKannWeg(id, e.art());
        } else if (dokumentart != null) {
            ports.einsortierung().einsortieren(id, e.art(), dokumentart.ziel(), e.personen(), e.hauptperson(), name(e.hauptperson()), datum);
        }
        ports.status().setzen(id, e.stufe() == Konfidenz.Stufe.AUTOMATISCH ? "FERTIG" : "BITTE_BESTAETIGEN");
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // Das Dokument bleibt unsortiert und kann von Hand eingeordnet werden.
    }

    /**
     * Stufe 3: Sind Regeln und Ähnlichkeit nicht sicher genug, wird das Sprachmodell gefragt. Seine Antwort zählt wie
     * ein zusätzliches Stichwort, hebt ein Dokument aber höchstens bis „bitte bestätigen“ – nie bis „automatisch“.
     * Grund (Messung an 221 bestätigten Dokumenten): Das Modell stimmt oft gerade dann zu, wenn die Regeln sich irren,
     * und seine eigene Sicherheitsangabe sagt darüber nichts aus.
     */
    private ArtErgebnis sprachmodellFragen(ArtErgebnis art, String text, List<Dokumentart> arten, List<String> hinweise) {
        if (ports.sprachmodell() == null || art.konfidenz().wert() >= Konfidenz.AUTOMATISCH || text.isBlank()) return art;
        try {
            var beispiele = AusBeispielenLernen.nachbarn(text, ports.gedaechtnis().beispiele()).stream()
                    .map(AusBeispielenLernen.Treffer::beispiel).toList();
            var vorschlag = ports.sprachmodell().einordnen(text, arten, beispiele);
            if (vorschlag.isPresent() && vorschlag.get().sicherheit() >= Konfidenz.BESTAETIGEN
                    && arten.stream().anyMatch(a -> a.schluessel().equals(vorschlag.get().art()))) {
                return hoechstensBestaetigen(ArtErkennung.plus(art, vorschlag.get().art(), 1, "Sprachmodell: " + vorschlag.get().begruendung()));
            }
        } catch (Sprachmodell.NichtErreichbar ex) {
            hinweise.add("Sprachmodell nicht erreichbar (" + ex.getMessage() + ")");
        }
        return art;
    }

    /** Knapp unter der Schwelle „automatisch“ deckeln. */
    static ArtErgebnis hoechstensBestaetigen(ArtErgebnis e) {
        if (e.konfidenz().wert() < Konfidenz.AUTOMATISCH) return e;
        return new ArtErgebnis(e.kandidaten(), new Konfidenz(Konfidenz.AUTOMATISCH - 0.01));
    }

    /** Antwort aus der Klärungs-Inbox: einsortieren und daraus lernen. */
    public void beantworten(UUID klaerungId, String art, PersonId person, String benutzer) {
        Klaerung k = ports.klaerungen().finde(klaerungId).orElseThrow(() -> new IllegalStateException("Diese Frage gibt es nicht."));
        uebernehmen(k.dokument(), art, person);
        ports.klaerungen().speichern(k.beantwortet(new Klaerung.Antwort(art, person, benutzer, Instant.now())));
        offeneNeuPruefen(k.dokument());
    }

    /** „Passt so“ für ein Dokument mit Status „bitte bestätigen“ (oder eine Korrektur von Hand). */
    public void bestaetigen(DokumentId id, String art, PersonId person) {
        uebernehmen(id, art, person);
        ports.klaerungen().offeneFuer(id).ifPresent(k ->
                ports.klaerungen().speichern(k.beantwortet(new Klaerung.Antwort(art, person, "bestätigt", Instant.now()))));
        offeneNeuPruefen(id);
    }

    /** Von Hand eingeordnet (Detailseite): nur lernen und offene Frage schließen – einsortiert ist schon. */
    public void vonHandEingeordnet(DokumentId id, String art, PersonId person) {
        DokumentDetail d = dokument(id);
        String text = d.text() == null ? "" : d.text();
        if (person != null) nummernLernen(text, person);
        if (!text.isBlank()) {
            ports.gedaechtnis().beispielMerken(Lernbeispiel.aus(id.toString(), art, text, person));
        }
        ports.klaerungen().offeneFuer(id).ifPresent(k ->
                ports.klaerungen().speichern(k.beantwortet(new Klaerung.Antwort(art, person, "von Hand", Instant.now()))));
        if (!"wartet".equals(d.status()) && !"läuft".equals(d.status())) ports.status().setzen(id, "FERTIG");
        offeneNeuPruefen(id);
    }

    /**
     * Nach einer Bestätigung weiß die Erkennung mehr: alle Dokumente mit offener Frage noch einmal prüfen lassen (im Hintergrund).
     * Fragen zum Stapel („Gehört dieses Foto …?“) bleiben, die betreffen keine Erkennung.
     */
    void offeneNeuPruefen(DokumentId ausser) {
        ports.klaerungen().offene().stream()
                .filter(k -> !k.dokument().equals(ausser))
                .filter(k -> k.vorschlaege().stream().noneMatch(v -> v.art() != null
                        && (v.art().startsWith(StapelPruefen.ZUSAMMEN) || v.art().equals(StapelPruefen.GETRENNT))))
                .map(Klaerung::dokument).distinct()
                .forEach(ports.neuPruefen()::einreihen);
    }

    private void uebernehmen(DokumentId id, String art, PersonId person) {
        DokumentDetail d = dokument(id);
        String text = d.text() == null ? "" : d.text();
        Dokumentart dokumentart = ports.arten().alle().stream().filter(a -> a.schluessel().equals(art)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Unbekannte Dokumentart " + art));
        PersonId hauptperson = null;
        if (dokumentart.kannWeg()) {
            ports.einsortierung().alsKannWeg(id, art);
        } else {
            PersonId haupt = person;
            Set<PersonId> personen = new LinkedHashSet<>();
            if (dokumentart.standardPerson() != null) {
                haupt = ports.personen().alle().stream().filter(p -> p.name().equalsIgnoreCase(dokumentart.standardPerson()))
                        .map(PersonAnsicht::id).findFirst().orElse(person);
                personen.add(haupt);
            }
            if (person != null) personen.add(person);
            ports.einsortierung().einsortieren(id, art, dokumentart.ziel(), personen, haupt, name(haupt),
                    Dokumentdatum.finde(text, erfasst(d)).orElse(null));
            if (person != null) nummernLernen(text, person);
            hauptperson = haupt;
        }
        ports.gedaechtnis().beispielMerken(Lernbeispiel.aus(id.toString(), art, text, hauptperson));
        ports.status().setzen(id, "FERTIG");
    }

    /** Beschriftete Nummern (Kunden-, Personal-, Versicherungsnummer …) der Person merken – wenn sie nicht schon jemand anderem gehören. */
    private void nummernLernen(String text, PersonId person) {
        Set<String> vergeben = ports.gedaechtnis().nummern().values().stream().flatMap(List::stream).collect(Collectors.toSet());
        neueNummern(text, vergeben).forEach(n -> ports.gedaechtnis().nummerMerken(person, n));
    }

    /** Beschriftete Nummern im Text, die noch niemandem gehören. */
    public static List<String> neueNummern(String text, Set<String> vergeben) {
        var neu = new LinkedHashSet<String>();
        Matcher m = NUMMER.matcher(text);
        while (m.find()) {
            String nummer = m.group(1);
            if (nummer.chars().filter(Character::isDigit).count() >= 3 && !vergeben.contains(nummer)) neu.add(nummer);
        }
        return List.copyOf(neu);
    }

    /** Stufe 1 (Regeln) und 2 (aus bestätigten Dokumenten) – ohne Sprachmodell, auch für die Auswertung. */
    public static ArtErgebnis artOhneSprachmodell(String text, List<Lernbeispiel> beispiele, List<Dokumentart> arten) {
        return AusBeispielenLernen.art(ArtErkennung.bewerte(text, arten), text, beispiele);
    }

    private List<PersonMerkmale> merkmale() {
        Map<PersonId, List<String>> nummern = ports.gedaechtnis().nummern();
        var liste = new ArrayList<PersonMerkmale>();
        for (PersonAnsicht p : ports.personen().alle()) {
            liste.add(new PersonMerkmale(p.id(), p.name(), p.haushalt(), nummern.getOrDefault(p.id(), List.of())));
        }
        return liste;
    }

    private String name(PersonId id) {
        if (id == null) return null;
        return ports.personen().alle().stream().filter(p -> p.id().equals(id)).map(PersonAnsicht::name).findFirst().orElse(null);
    }

    private DokumentDetail dokument(DokumentId id) {
        return ports.dokumente().finde(id).orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
    }

    private static LocalDate erfasst(DokumentDetail d) {
        return d.erfasstAm().atZone(ZoneId.of("Europe/Berlin")).toLocalDate();
    }
}
