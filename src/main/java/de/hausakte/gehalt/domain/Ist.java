package de.hausakte.gehalt.domain;

/** Was laut Abrechnung bezahlt wurde (Minuten), zum Abgleich mit dem Dienstplan. */
public record Ist(int minutenNormal, int minutenT1, int nachtMinuten, int sonntagOderFeiertag50Minuten, int feiertag100Minuten,
                  int urlaubMinuten, int krankMinuten) {
}
