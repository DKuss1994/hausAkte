package de.hausakte.gehalt.domain;

/** Was laut Dienstplan und Tarif für einen Monat zu bezahlen wäre (Minuten und Euro). */
public record Soll(int minutenNormal, int minutenT1, int nachtMinuten, int sonntagMinuten, int feiertagMinuten,
                   int mehrarbeitMinuten, Geldbetrag grundlohn, Geldbetrag nachtZuschlag, Geldbetrag sonntagZuschlag,
                   Geldbetrag feiertagZuschlag) {
}
