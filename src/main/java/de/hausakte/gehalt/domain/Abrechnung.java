package de.hausakte.gehalt.domain;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Eine ausgelesene Gehaltsabrechnung mit den Ergebnissen der rechnerischen Prüfung ({@code befunde}). */
public record Abrechnung(YearMonth monat, String arbeitgeber, List<Position> positionen, Geldbetrag brutto,
                         Map<String, Geldbetrag> abzuege, Geldbetrag summeAbzuege, Geldbetrag netto, Geldbetrag auszahlung,
                         List<String> befunde, List<String> hinweise) {

    /** {@code hinweise}: automatisch berichtigte Lesefehler – zur Info, keine Auffälligkeit. */
    public Abrechnung {
        befunde = befunde == null ? List.of() : List.copyOf(befunde);
        hinweise = hinweise == null ? List.of() : List.copyOf(hinweise);
    }

    public Abrechnung(YearMonth monat, String arbeitgeber, List<Position> positionen, Geldbetrag brutto,
                      Map<String, Geldbetrag> abzuege, Geldbetrag summeAbzuege, Geldbetrag netto, Geldbetrag auszahlung,
                      List<String> befunde) {
        this(monat, arbeitgeber, positionen, brutto, abzuege, summeAbzuege, netto, auszahlung, befunde, List.of());
    }

    public boolean istSicher() {
        return befunde.isEmpty() && monat != null && brutto != null && netto != null
                && positionen.stream().noneMatch(Position::unsicher);
    }

    /** Rechnet alles nach: Zeilen, Summen, Abzüge, Netto – und ob die Stundensätze zum Monat passen. */
    public Abrechnung geprueft(Tarif tarif) {
        if (positionen.isEmpty()) return nurEckdatenGeprueft();
        var b = new ArrayList<String>();
        var h = new ArrayList<String>();
        var geprueft = new ArrayList<Position>();
        var positionen = ueberBruttoBerichtigt(h);
        for (Position p : positionen) {
            if (p.betrag() == null) {
                b.add("Lohnart " + p.lohnart() + " (" + p.text() + "): Betrag nicht lesbar, erwartet " + p.erwartet().anzeige() + ".");
                geprueft.add(p.markiert());
            } else if (!p.erwartet().ungefaehrGleich(p.betrag())) {
                b.add("Lohnart " + p.lohnart() + " (" + p.text() + "): " + p.stunden().toPlainString().replace('.', ',') + " Std. × "
                        + p.satz().anzeige() + (p.zuschlagProzent() == null ? "" : " × " + p.zuschlagProzent() + " %")
                        + " = " + p.erwartet().anzeige() + ", gelesen " + p.betrag().anzeige() + ".");
                geprueft.add(p.markiert());
            } else {
                geprueft.add(p);
            }
        }
        if (monat == null) b.add("Abrechnungsmonat nicht lesbar.");
        if (brutto == null) {
            b.add("Gesamtbrutto nicht lesbar.");
        } else {
            Geldbetrag summe = geprueft.stream().map(p -> p.betrag() == null ? p.erwartet() : p.betrag())
                    .reduce(Geldbetrag.NULL, Geldbetrag::plus);
            if (!summe.ungefaehrGleich(brutto)) {
                b.add("Summe der Lohnarten " + summe.anzeige() + " passt nicht zum Gesamtbrutto " + brutto.anzeige() + ".");
            }
        }
        if (summeAbzuege != null) {
            Geldbetrag einzeln = abzuege.values().stream().reduce(Geldbetrag.NULL, Geldbetrag::plus);
            boolean summeBestaetigt = brutto != null && netto != null && brutto.minus(summeAbzuege).ungefaehrGleich(netto);
            if (!einzeln.ungefaehrGleich(summeAbzuege) && summeBestaetigt) {
                h.add("Einzelne Abzüge nicht sicher lesbar (zusammen " + einzeln.anzeige() + ") – die Summe "
                        + summeAbzuege.anzeige() + " passt aber genau zu Brutto und Netto.");
            } else if (!einzeln.ungefaehrGleich(summeAbzuege)) {
                b.add("Summe der einzelnen Abzüge " + einzeln.anzeige() + " passt nicht zu „Summe gesetzlicher Abzüge“ "
                        + summeAbzuege.anzeige() + " (Zeile fehlt oder verlesen).");
            }
            if (brutto != null && netto != null && !brutto.minus(summeAbzuege).ungefaehrGleich(netto)) {
                b.add("Brutto − Abzüge = " + brutto.minus(summeAbzuege).anzeige() + ", gelesenes Netto " + netto.anzeige() + ".");
            }
        } else {
            b.add("Summe der gesetzlichen Abzüge nicht lesbar.");
        }
        if (monat != null) {
            for (Position p : geprueft) {
                if (p.zuschlagProzent() != null || !istGrundlohn(p.text())) continue;
                var normal = tarif.satz("", monat.atDay(1));
                var t1 = tarif.satz("Tagschicht 1", monat.atDay(1));
                if (!p.satz().equals(normal) && !p.satz().equals(t1)) {
                    b.add("Monat " + "%02d.%d".formatted(monat.getMonthValue(), monat.getYear()) + " bitte prüfen: Stundensatz "
                            + p.satz().anzeige().replace(" €", "") + " € passt laut Tarif nicht zu diesem Monat.");
                    break;
                }
            }
        }
        return new Abrechnung(monat, arbeitgeber, geprueft, brutto, abzuege, summeAbzuege, netto, auszahlung, b, h);
    }

    /** Anderes Abrechnungsformat (anderer Arbeitgeber/Lohnprogramm): nur Monat, Brutto, Netto – keine Zeilen- oder Tarifprüfung. */
    private Abrechnung nurEckdatenGeprueft() {
        var b = new ArrayList<String>();
        if (monat == null) b.add("Abrechnungsmonat nicht lesbar.");
        if (brutto == null) b.add("Brutto nicht lesbar.");
        if (netto == null) b.add("Netto nicht lesbar.");
        if (brutto != null && netto != null && netto.compareTo(brutto) > 0) b.add("Netto ist größer als Brutto – bitte prüfen.");
        return new Abrechnung(monat, arbeitgeber, positionen, brutto, abzuege, summeAbzuege, netto, auszahlung, b,
                List.of("Anderes Abrechnungsformat: nur Monat, Brutto und Netto ausgelesen, keine Prüfung der Lohnarten und des Tarifs."));
    }

    /**
     * Einzelne verlesene Ziffern: Ergibt die Summe genau das Brutto, wenn man bei allen unstimmigen bzw. unlesbaren Zeilen
     * Stunden × Satz nimmt, gilt das als bestätigt – die Zeilen werden berichtigt und als Hinweis vermerkt.
     */
    private List<Position> ueberBruttoBerichtigt(List<String> hinweise) {
        var unstimmig = positionen.stream().filter(p -> p.betrag() == null || !p.erwartet().ungefaehrGleich(p.betrag())).toList();
        if (unstimmig.isEmpty() || brutto == null) return positionen;
        Geldbetrag mitErwartet = positionen.stream().map(p -> unstimmig.contains(p) ? p.erwartet() : p.betrag())
                .reduce(Geldbetrag.NULL, Geldbetrag::plus);
        if (!mitErwartet.ungefaehrGleich(brutto)) return positionen;
        var neu = new ArrayList<Position>();
        for (Position p : positionen) {
            if (!unstimmig.contains(p)) {
                neu.add(p);
                continue;
            }
            hinweise.add("Lohnart " + p.lohnart() + " (" + p.text() + "): " + (p.betrag() == null ? "unlesbar" : "gelesen " + p.betrag().anzeige())
                    + ", berichtigt auf " + p.erwartet().anzeige() + " (Stunden × Satz, passt zum Gesamtbrutto).");
            neu.add(new Position(p.lohnart(), p.text(), p.stunden(), p.satz(), p.zuschlagProzent(), p.erwartet(), false));
        }
        return neu;
    }

    /** Übernimmt die von Hand berichtigten Werte und rechnet alles neu nach. */
    public Abrechnung korrigiert(Korrektur k, Tarif tarif) {
        var neu = new ArrayList<Position>();
        for (int i = 0; i < positionen.size(); i++) {
            Position p = positionen.get(i);
            neu.add(new Position(p.lohnart(), p.text(), k.stunden().getOrDefault(i, p.stunden()), p.satz(), p.zuschlagProzent(),
                    k.betraege().getOrDefault(i, p.betrag()), false));
        }
        return new Abrechnung(k.monat() != null ? k.monat() : monat, arbeitgeber, neu, k.brutto() != null ? k.brutto() : brutto,
                abzuege, k.summeAbzuege() != null ? k.summeAbzuege() : summeAbzuege, k.netto() != null ? k.netto() : netto,
                k.auszahlung() != null ? k.auszahlung() : auszahlung, List.of(), List.of()).geprueft(tarif);
    }

    /** Bezahlte Stunden nach Art, zum Abgleich mit dem Dienstplan. */
    public Ist ist(Tarif tarif) {
        int normal = 0, t1 = 0, nacht = 0, s50 = 0, f100 = 0, urlaub = 0, krank = 0;
        for (Position p : positionen) {
            int min = p.stunden().multiply(BigDecimal.valueOf(60)).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
            String t = p.text().toLowerCase(Locale.GERMAN);
            if (p.zuschlagProzent() != null) {
                switch (p.zuschlagProzent()) {
                    case 10 -> nacht += min;
                    case 50 -> s50 += min;
                    case 100 -> f100 += min;
                    default -> { }
                }
            } else if (t.contains("urlaub")) {
                urlaub += min;
            } else if (t.contains("entgeltfortzahlung") || t.contains("krank")) {
                krank += min;
            } else if (monat != null && p.satz().equals(tarif.satz("Tagschicht 1", monat.atDay(1)))) {
                t1 += min;
            } else {
                normal += min;
            }
        }
        return new Ist(normal, t1, nacht, s50, f100, urlaub, krank);
    }

    private static boolean istGrundlohn(String text) {
        String t = text.toLowerCase(Locale.GERMAN);
        return t.contains("zeitlohn") || t.contains("stundenlohn") || t.contains("grundlohn");
    }
}
