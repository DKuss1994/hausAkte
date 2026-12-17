package de.hausakte.gehalt.domain;

import java.util.ArrayList;
import java.util.List;

/** Dienstplan (Soll nach Tarif) gegen Abrechnung (Ist). Abweichungen sind Hinweise zum Nachfragen, keine Vorwürfe. */
public record Abgleich(List<Zeile> zeilen, List<String> hinweise) {

    public record Zeile(String name, String soll, String ist, boolean abweichung) {
    }

    static final int TOLERANZ_MINUTEN = 15;

    public static Abgleich vergleiche(Soll soll, Ist ist) {
        var zeilen = List.of(
                zeile("Stunden Grundsatz", soll.minutenNormal(), ist.minutenNormal()),
                zeile("Stunden T1-Satz", soll.minutenT1(), ist.minutenT1()),
                zeile("Nachtstunden (10 %)", soll.nachtMinuten(), ist.nachtMinuten()),
                zeile("Sonntagsstunden (50 %)", soll.sonntagMinuten(), ist.sonntagOderFeiertag50Minuten()),
                zeile("Feiertagsstunden (100 %)", soll.feiertagMinuten(), ist.feiertag100Minuten()));
        var hinweise = new ArrayList<String>();
        if (ist.krankMinuten() > 0) {
            hinweise.add("Krankheit (Entgeltfortzahlung " + dezimal(ist.krankMinuten()) + " Std.): An diesen Tagen fehlen geplante "
                    + "Dienste – Plan und Abrechnung können dann nicht genau übereinstimmen.");
        }
        if (ist.urlaubMinuten() > 0) hinweise.add("Urlaubsentgelt " + dezimal(ist.urlaubMinuten()) + " Std. (im Plan ohne Arbeitszeit).");
        if (soll.mehrarbeitMinuten() > 0) {
            hinweise.add("Laut Plan " + hhmm(soll.mehrarbeitMinuten()) + " Std. Mehrarbeit (ab der 241. Stunde, 25 %).");
        }
        hinweise.add("Rechenhilfe nach MTV/LTV NRW Sicherheitsdienstleistungen – keine Rechtsberatung.");
        return new Abgleich(zeilen, hinweise);
    }

    private static Zeile zeile(String name, int soll, int ist) {
        return new Zeile(name, hhmm(soll), hhmm(ist), Math.abs(soll - ist) >= TOLERANZ_MINUTEN);
    }

    static String hhmm(int minuten) {
        return "%d:%02d".formatted(minuten / 60, minuten % 60);
    }

    static String dezimal(int minuten) {
        return String.format(java.util.Locale.GERMANY, "%.2f", minuten / 60.0);
    }
}
