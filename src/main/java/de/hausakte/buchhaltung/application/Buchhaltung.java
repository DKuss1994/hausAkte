package de.hausakte.buchhaltung.application;

import de.hausakte.buchhaltung.domain.Buchung;
import de.hausakte.buchhaltung.domain.Kategorie;
import de.hausakte.buchhaltung.domain.Rechnung;
import de.hausakte.buchhaltung.domain.Rechnungsnummer;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Rechnungen schreiben, stellen, als bezahlt buchen, stornieren; EÜR-Journal führen. */
public class Buchhaltung {

    /** Port: Datenhaltung. */
    public interface Speicher {
        List<Rechnung.Kunde> kunden();

        Optional<Rechnung.Kunde> kunde(UUID id);

        void kundeSpeichern(Rechnung.Kunde kunde);

        List<Rechnung> rechnungen(int jahr);

        Optional<Rechnung> rechnung(UUID id);

        /** Legt an oder ändert einen Entwurf (samt Positionen). */
        void entwurfSpeichern(Rechnung entwurf);

        void entwurfLoeschen(UUID id);

        /** Nächste laufende Nummer des Jahres – atomar, lückenlos. */
        int naechsteNummer(int jahr);

        void gestellt(UUID id, String nummer, LocalDate datum, UUID dokumentId);

        void status(UUID id, Rechnung.Status status, LocalDate bezahltAm);

        void buchen(Buchung buchung);

        List<Buchung> buchungen(int jahr);

        Optional<Buchung> buchung(UUID id);

        boolean storniert(UUID buchung);

        /** Belege der Art „Selbstständigkeit“ ohne Buchung (für „noch zu buchen“). */
        List<Beleg> offeneBelege();

        Firma firma();

        void firmaSpeichern(Firma firma);
    }

    /** Angaben des Rechnungsstellers inkl. Inhaber-Person (für Gewinn und Steuer). */
    public record Firma(Rechnung.Firma angaben, UUID inhaber) {
    }

    public record Beleg(UUID dokument, String titel, LocalDate datum, Long vermuteterBetrag) {
    }

    /** Port: Rechnung als PDF. */
    public interface PdfErzeuger {
        byte[] pdf(Rechnung rechnung, Rechnung.Firma firma, Rechnung storniert);
    }

    /** Port: PDF ins Archiv legen; liefert die Dokument-ID. */
    public interface Archiv {
        Optional<UUID> ablegen(String dateiname, byte[] pdf, UUID person);
    }

    private final Speicher speicher;
    private final PdfErzeuger pdf;
    private final Archiv archiv;
    private final Clock uhr;

    public Buchhaltung(Speicher speicher, PdfErzeuger pdf, Archiv archiv, Clock uhr) {
        this.speicher = speicher;
        this.pdf = pdf;
        this.archiv = archiv;
        this.uhr = uhr;
    }

    public Speicher daten() {
        return speicher;
    }

    public UUID kundeAnlegen(String name, String anschrift, String email) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Bitte einen Namen angeben.");
        var k = new Rechnung.Kunde(UUID.randomUUID(), name.strip(), anschrift == null ? "" : anschrift.strip(), blankZuNull(email));
        speicher.kundeSpeichern(k);
        return k.id();
    }

    public UUID entwurf(UUID kunde, String leistungszeitraum, List<Rechnung.Position> positionen) {
        Rechnung.Kunde k = speicher.kunde(kunde).orElseThrow(() -> new IllegalArgumentException("Diesen Kunden gibt es nicht."));
        var r = new Rechnung(UUID.randomUUID(), null, k, null, leistungszeitraum == null ? "" : leistungszeitraum.strip(),
                Rechnung.Status.ENTWURF, null, null, null, nummeriert(positionen));
        speicher.entwurfSpeichern(r);
        return r.id();
    }

    public void entwurfAendern(UUID id, UUID kunde, String leistungszeitraum, List<Rechnung.Position> positionen) {
        Rechnung alt = entwurfOderFehler(id);
        Rechnung.Kunde k = speicher.kunde(kunde).orElseThrow(() -> new IllegalArgumentException("Diesen Kunden gibt es nicht."));
        speicher.entwurfSpeichern(new Rechnung(alt.id(), null, k, null, leistungszeitraum == null ? "" : leistungszeitraum.strip(),
                Rechnung.Status.ENTWURF, null, null, null, nummeriert(positionen)));
    }

    public void entwurfLoeschen(UUID id) {
        entwurfOderFehler(id);
        speicher.entwurfLoeschen(id);
    }

    /** Vergibt die nächste Nummer, erzeugt das PDF und legt es im Archiv ab. Danach ist die Rechnung unveränderbar. */
    public String stellen(UUID id) {
        Rechnung r = entwurfOderFehler(id);
        Firma firma = speicher.firma();
        var fehlt = r.fehlendeAngaben(firma.angaben());
        if (!fehlt.isEmpty()) throw new IllegalArgumentException("Es fehlen Pflichtangaben: " + String.join(", ", fehlt) + ".");
        if (r.summeCent() <= 0) throw new IllegalArgumentException("Die Rechnungssumme muss größer als 0 sein.");
        LocalDate heute = LocalDate.now(uhr);
        String nummer = Rechnungsnummer.format(heute.getYear(), speicher.naechsteNummer(heute.getYear()));
        Rechnung gestellt = new Rechnung(r.id(), nummer, r.kunde(), heute, r.leistungszeitraum(), Rechnung.Status.GESTELLT,
                null, null, null, r.positionen());
        UUID dokument = archiv.ablegen("Rechnung " + nummer + ".pdf", pdf.pdf(gestellt, firma.angaben(), null), firma.inhaber()).orElse(null);
        speicher.gestellt(id, nummer, heute, dokument);
        return nummer;
    }

    /** Zahlungseingang: bucht die Einnahme am Tag der Zahlung (Zuflussprinzip). */
    public void bezahlt(UUID id, LocalDate am, String von) {
        Rechnung r = speicher.rechnung(id).orElseThrow(() -> new IllegalArgumentException("Diese Rechnung gibt es nicht."));
        if (r.status() != Rechnung.Status.GESTELLT || r.istStorno()) throw new IllegalArgumentException("Nur gestellte Rechnungen können bezahlt werden.");
        speicher.buchen(new Buchung(UUID.randomUUID(), am, Kategorie.ERLOESE, r.summeCent(), "Rechnung " + r.nummer() + " – " + r.kunde().name(),
                r.dokumentId(), r.id(), null, speicher.firma().inhaber(), von));
        speicher.status(id, Rechnung.Status.BEZAHLT, am);
    }

    /** Storniert eine gestellte Rechnung mit einer Stornorechnung (eigene Nummer); war sie bezahlt, wird auch die Einnahme storniert. */
    public String stornieren(UUID id, String von) {
        Rechnung r = speicher.rechnung(id).orElseThrow(() -> new IllegalArgumentException("Diese Rechnung gibt es nicht."));
        if (r.istStorno() || (r.status() != Rechnung.Status.GESTELLT && r.status() != Rechnung.Status.BEZAHLT)) {
            throw new IllegalArgumentException("Nur gestellte oder bezahlte Rechnungen können storniert werden.");
        }
        LocalDate heute = LocalDate.now(uhr);
        if (r.status() == Rechnung.Status.BEZAHLT) {
            speicher.buchungen(r.bezahltAm().getYear()).stream()
                    .filter(b -> r.id().equals(b.rechnungId()) && b.stornoZu() == null && !speicher.storniert(b.id()))
                    .forEach(b -> speicher.buchen(b.storno(UUID.randomUUID(), heute, von)));
        }
        var negativ = r.positionen().stream().map(p -> new Rechnung.Position(p.nr(), p.beschreibung(), p.menge().negate(), p.einheit(),
                p.einzelpreisCent())).toList();
        String nummer = Rechnungsnummer.format(heute.getYear(), speicher.naechsteNummer(heute.getYear()));
        Rechnung storno = new Rechnung(UUID.randomUUID(), nummer, r.kunde(), heute, r.leistungszeitraum(), Rechnung.Status.GESTELLT,
                null, r.id(), null, negativ);
        speicher.entwurfSpeichern(new Rechnung(storno.id(), null, r.kunde(), null, r.leistungszeitraum(), Rechnung.Status.ENTWURF,
                null, r.id(), null, negativ));
        Firma firma = speicher.firma();
        UUID dokument = archiv.ablegen("Stornorechnung " + nummer + ".pdf", pdf.pdf(storno, firma.angaben(), r), firma.inhaber()).orElse(null);
        speicher.gestellt(storno.id(), nummer, heute, dokument);
        speicher.status(id, Rechnung.Status.STORNIERT, r.bezahltAm());
        return nummer;
    }

    /** Ausgabe oder sonstige Einnahme buchen, optional mit Beleg aus dem Archiv. */
    public UUID buchen(LocalDate datum, Kategorie kategorie, long cent, String beschreibung, UUID beleg, String von) {
        if (cent <= 0) throw new IllegalArgumentException("Bitte einen Betrag größer als 0 angeben.");
        var b = new Buchung(UUID.randomUUID(), datum, kategorie, cent, beschreibung == null ? "" : beschreibung.strip(), beleg, null, null,
                speicher.firma().inhaber(), von);
        speicher.buchen(b);
        return b.id();
    }

    public void buchungStornieren(UUID id, String von) {
        Buchung b = speicher.buchung(id).orElseThrow(() -> new IllegalArgumentException("Diese Buchung gibt es nicht."));
        if (b.stornoZu() != null || speicher.storniert(id)) throw new IllegalArgumentException("Diese Buchung ist schon storniert.");
        speicher.buchen(b.storno(UUID.randomUUID(), LocalDate.now(uhr), von));
    }

    public record Jahresuebersicht(int jahr, List<Buchung> buchungen, Map<Kategorie, Long> jeKategorie, long einnahmen, long ausgaben) {
        public long gewinn() {
            return einnahmen - ausgaben;
        }
    }

    public Jahresuebersicht uebersicht(int jahr) {
        var liste = speicher.buchungen(jahr);
        var je = new EnumMap<Kategorie, Long>(Kategorie.class);
        long ein = 0, aus = 0;
        for (Buchung b : liste) {
            je.merge(b.kategorie(), b.cent(), Long::sum);
            if (b.kategorie().einnahme) ein += b.cent();
            else aus += b.cent();
        }
        return new Jahresuebersicht(jahr, liste, je, ein, aus);
    }

    private Rechnung entwurfOderFehler(UUID id) {
        Rechnung r = speicher.rechnung(id).orElseThrow(() -> new IllegalArgumentException("Diese Rechnung gibt es nicht."));
        if (r.status() != Rechnung.Status.ENTWURF) throw new IllegalArgumentException("Gestellte Rechnungen können nicht mehr geändert werden.");
        return r;
    }

    private static List<Rechnung.Position> nummeriert(List<Rechnung.Position> positionen) {
        var liste = new ArrayList<Rechnung.Position>();
        int nr = 1;
        for (var p : positionen) {
            if (p.beschreibung().isBlank() && p.einzelpreisCent() == 0) continue; // leere Formularzeile
            if (p.menge().compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException("Die Menge muss größer als 0 sein.");
            liste.add(new Rechnung.Position(nr++, p.beschreibung().strip(), p.menge(), p.einheit() == null ? "" : p.einheit().strip(),
                    p.einzelpreisCent()));
        }
        return liste;
    }

    private static String blankZuNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
