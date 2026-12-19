package de.hausakte.buchhaltung.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Eine Ausgangsrechnung. Nach dem Stellen unveränderbar; Korrektur nur per Stornorechnung. */
public record Rechnung(UUID id, String nummer, Kunde kunde, LocalDate rechnungsdatum, String leistungszeitraum, Status status,
                       LocalDate bezahltAm, UUID stornoZu, UUID dokumentId, List<Position> positionen) {

    public enum Status { ENTWURF, GESTELLT, BEZAHLT, STORNIERT }

    public record Kunde(UUID id, String name, String anschrift, String email) {
    }

    public record Position(int nr, String beschreibung, BigDecimal menge, String einheit, long einzelpreisCent) {
        public long betragCent() {
            return menge.multiply(BigDecimal.valueOf(einzelpreisCent)).setScale(0, RoundingMode.HALF_UP).longValueExact();
        }
    }

    public Rechnung {
        positionen = List.copyOf(positionen);
    }

    public long summeCent() {
        return positionen.stream().mapToLong(Position::betragCent).sum();
    }

    public boolean istStorno() {
        return stornoZu != null;
    }

    /** Pflichtangaben nach § 14 Abs. 4 UStG (Kleinunternehmer: ohne Steuerausweis) – leer, wenn alles da ist. */
    public List<String> fehlendeAngaben(Firma firma) {
        var fehlt = new java.util.ArrayList<String>();
        if (firma.name().isBlank() || firma.anschrift().isBlank()) fehlt.add("Name und Anschrift des Unternehmers (Einstellungen)");
        if (firma.steuernummer().isBlank()) fehlt.add("Steuernummer (Einstellungen)");
        if (kunde == null || kunde.name().isBlank() || kunde.anschrift().isBlank()) fehlt.add("Name und Anschrift des Kunden");
        if (leistungszeitraum.isBlank()) fehlt.add("Zeitpunkt bzw. Zeitraum der Leistung");
        if (positionen.isEmpty()) fehlt.add("mindestens eine Position (Menge und Art der Leistung)");
        if (positionen.stream().anyMatch(p -> p.beschreibung().isBlank())) fehlt.add("Beschreibung jeder Position");
        return fehlt;
    }

    /** Angaben des Rechnungsstellers. */
    public record Firma(String name, String anschrift, String steuernummer, String email, String iban, String bic, String bank,
                        boolean kleinunternehmer) {
        public static final String HINWEIS_19 = "Gemäß § 19 UStG wird keine Umsatzsteuer berechnet.";
    }
}
