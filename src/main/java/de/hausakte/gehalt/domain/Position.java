package de.hausakte.gehalt.domain;

import java.math.BigDecimal;

/** Eine Lohnart-Zeile; {@code betrag} ist {@code null}, wenn er nicht lesbar war. */
public record Position(String lohnart, String text, BigDecimal stunden, Geldbetrag satz, Integer zuschlagProzent,
                       Geldbetrag betrag, boolean unsicher) {

    /** Stunden × Satz (× Zuschlag) – so müsste der Betrag lauten. */
    public Geldbetrag erwartet() {
        if (istPauschale()) return betrag == null ? Geldbetrag.NULL : betrag;
        int prozent = zuschlagProzent == null ? 100 : zuschlagProzent;
        return Geldbetrag.ausDezimal(stunden.multiply(satz.alsDezimal()).multiply(BigDecimal.valueOf(prozent))
                .divide(BigDecimal.valueOf(100)));
    }

    /** Betrag ohne Stunden und Satz (z. B. Prämie). */
    public boolean istPauschale() {
        return stunden.signum() == 0 && satz.equals(Geldbetrag.NULL);
    }

    Position markiert() {
        return new Position(lohnart, text, stunden, satz, zuschlagProzent, betrag, true);
    }
}
