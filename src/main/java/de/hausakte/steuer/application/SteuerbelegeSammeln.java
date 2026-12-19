package de.hausakte.steuer.application;

import de.hausakte.identity.PersonId;
import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.steuer.domain.Steuerposten;
import de.hausakte.steuer.domain.Steuerposten.Kategorie;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Prüft eingeordnete Dokumente auf steuerlich relevante Beträge und legt sie als Posten des passenden Jahres ab.
 * Läuft im Hintergrund (Schritt {@value #SCHRITT}); ein Dokument wird neu geprüft, wenn sich seine Art ändert.
 * Von Hand geänderte oder verworfene Posten bleiben unangetastet.
 */
public class SteuerbelegeSammeln implements JobBearbeiter {

    public static final String SCHRITT = "STEUER";

    /** Ein Beleg mit allem, was zum Lesen nötig ist. */
    public record Beleg(UUID id, String art, String text, LocalDate datum, LocalDate erfasst, Optional<PersonId> person) {
    }

    /** Gelesener Betrag; jahr = Jahr der Zahlung/des Zeitraums, falls erkennbar. */
    public record Gelesen(Kategorie kategorie, long cent, Integer jahr, String beschreibung) {
    }

    public record Posten(UUID id, UUID dokument, int jahr, Kategorie kategorie, long cent, PersonId person, String beschreibung,
                         String quelle, String status) {
        public static final String VORSCHLAG = "VORSCHLAG", BESTAETIGT = "BESTAETIGT", VERWORFEN = "VERWORFEN";
    }

    /** Port: Betrag lesen (Sprachmodell). Leer, wenn nichts Passendes gefunden wurde. */
    public interface Leser {
        /** @throws RuntimeException wenn das Sprachmodell nicht erreichbar ist – dann wird später erneut versucht */
        List<Gelesen> lies(Beleg beleg, List<Kategorie> kategorien);
    }

    /** Port: Belege und Posten. */
    public interface Ablage {
        Optional<Beleg> beleg(UUID dokument);

        /** Ersetzt die automatisch erzeugten Posten des Dokuments; bestätigte/verworfene bleiben. Merkt sich die geprüfte Art. */
        void ersetzen(UUID dokument, String art, List<Posten> neu);

        /** Gelesenen Steuerbescheid speichern und die Einspruchsfrist eintragen. */
        default void bescheid(UUID dokument, de.hausakte.steuer.domain.BescheidLeser.Bescheid bescheid) {
        }
    }

    private final Ablage ablage;
    private final Leser leser;

    public SteuerbelegeSammeln(Ablage ablage, Leser leser) {
        this.ablage = ablage;
        this.leser = leser;
    }

    @Override
    public String schritt() {
        return SCHRITT;
    }

    @Override
    public void bearbeite(UUID dokument) {
        Beleg b = ablage.beleg(dokument).orElse(null);
        if (b == null) return;
        de.hausakte.steuer.domain.BescheidLeser.lies(b.text()).ifPresent(x -> ablage.bescheid(b.id(), x));
        List<Kategorie> kategorien = Steuerposten.kategorien(b.art(), b.text());
        var posten = new ArrayList<Posten>();
        if (!kategorien.isEmpty()) {
            List<Gelesen> gelesen;
            String quelle = "Sprachmodell";
            if (leser != null) {
                gelesen = leser.lies(b, kategorien);
            } else {
                quelle = "Betragssuche";
                Long betrag = Steuerposten.gesamtbetrag(b.text());
                gelesen = betrag == null ? List.of() : List.of(new Gelesen(kategorien.getFirst(), betrag, null, null));
            }
            int standardJahr = (b.datum() != null ? b.datum() : b.erfasst()).getYear();
            for (Gelesen g : gelesen) {
                if (g.cent() <= 0 || !kategorien.contains(g.kategorie()) && !euer(g.kategorie(), kategorien)) continue;
                int jahr = g.jahr() != null ? g.jahr() : standardJahr; // Zahlungsjahr laut Beleg (z. B. Bescheid von 2026 über 2025)
                posten.add(new Posten(UUID.randomUUID(), b.id(), jahr, g.kategorie(), g.cent(),
                        g.kategorie().jePerson ? b.person().orElse(null) : null, g.beschreibung(), quelle, Posten.VORSCHLAG));
            }
        }
        ablage.ersetzen(dokument, b.art(), posten);
    }

    private static boolean euer(Kategorie k, List<Kategorie> erlaubt) {
        return k == Kategorie.EUER_EINNAHME && erlaubt.contains(Kategorie.EUER_AUSGABE);
    }

    @Override
    public void endgueltigFehlgeschlagen(UUID dokument, String grund) {
        // nicht endlos wiederholen: als geprüft (ohne Posten) merken – bei geänderter Art wird neu geprüft
        ablage.beleg(dokument).ifPresent(b -> ablage.ersetzen(dokument, b.art(), List.of()));
    }
}
