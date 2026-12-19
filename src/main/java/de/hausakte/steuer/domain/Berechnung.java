package de.hausakte.steuer.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Schätzt die Einkommensteuer nach dem Rechengang in docs/steuer/&lt;jahr&gt;.md, Abschnitt „Rechengang“ – für
 * Zusammenveranlagung (Splitting) und Einzelveranlagung, damit die günstigere sichtbar wird.
 *
 * <p>Bewusste Vereinfachungen (stehen auch auf der Seite): keine Kirchensteuer, Basis-Krankenversicherung immer mit
 * Krankengeldanspruch (4 % Kürzung), eigener Pkw (keine 4 500-€-Grenze), Kinder bei beiden Ehegatten, bei
 * Einzelveranlagung Kinderbetreuung und § 35a je zur Hälfte (§ 26a Abs. 2 Satz 2).
 */
public final class Berechnung {

    public enum Veranlagung { ZUSAMMEN, EINZELN }

    public record Schritt(String text, long cent, boolean summe) {
    }

    /** @param erstattung positiv = Erstattung, negativ = Nachzahlung */
    public record Ergebnis(Veranlagung veranlagung, List<Schritt> schritte, long einkommensteuer, long soli,
                           long gezahlt, long erstattung, boolean kinderfreibetragGuenstiger) {

        public long steuerGesamt() {
            return einkommensteuer + soli;
        }
    }

    public record Vergleich(Ergebnis zusammen, Ergebnis einzeln) {
        public Ergebnis besser() {
            return einzeln == null || zusammen.steuerGesamt() <= einzeln.steuerGesamt() ? zusammen : einzeln;
        }

        /** Zum Anzeigen: Zusammenveranlagung und, falls gerechnet, Einzelveranlagung. */
        public List<Ergebnis> alle() {
            return einzeln == null ? List.of(zusammen) : List.of(zusammen, einzeln);
        }

        public long vorteil() {
            return einzeln == null ? 0 : Math.abs(zusammen.steuerGesamt() - einzeln.steuerGesamt());
        }
    }

    private final Steuerregeln r;

    public Berechnung(Steuerregeln regeln) {
        this.r = regeln;
    }

    public Vergleich vergleiche(Angaben a) {
        if (a.partner().size() == 1) return new Vergleich(rechne(a.partner(), a, 1, Veranlagung.EINZELN, ""), null);
        Ergebnis zusammen = rechne(a.partner(), a, 2, Veranlagung.ZUSAMMEN, "");
        var schritte = new ArrayList<Schritt>();
        long est = 0, soli = 0, gezahlt = 0;
        boolean kfb = false;
        for (Angaben.Person p : a.partner()) {
            Ergebnis e = rechne(List.of(p), a, 1, Veranlagung.EINZELN, p.name() + ": ");
            schritte.addAll(e.schritte());
            est += e.einkommensteuer();
            soli += e.soli();
            gezahlt += e.gezahlt();
            kfb |= e.kinderfreibetragGuenstiger();
        }
        return new Vergleich(zusammen, new Ergebnis(Veranlagung.EINZELN, schritte, est, soli, gezahlt, gezahlt - est - soli, kfb));
    }

    /**
     * @param anteil 2 = Zusammenveranlagung (Splitting, doppelte Höchstbeträge, Haushaltsposten voll);
     *               1 = eine Person allein (bei zwei Partnern in der Erklärung: Haushaltsposten zur Hälfte)
     */
    Ergebnis rechne(List<Angaben.Person> personen, Angaben a, int anteil, Veranlagung art, String vor) {
        boolean ehepaar = a.partner().size() == 2;
        double haushaltsanteil = anteil == 2 || !ehepaar ? 1.0 : 0.5;
        var s = new ArrayList<Schritt>();

        long summeEinkuenfte = 0, lohnersatzPv = 0, rvAn = 0, rvAg = 0, kv = 0, pv = 0, av = 0, gezahlt = 0, sonstigeHoechst = 0;
        for (Angaben.Person p : personen) {
            String wer = ehepaar && anteil == 2 ? p.name() + ": " : vor;
            if (p.arbeitnehmer()) {
                long fahrt = (long) p.fahrtKm() * p.fahrtTage() * r.entfernungspauschaleJeKm();
                long homeoffice = Math.min((long) p.homeofficeTage() * r.homeofficeJeTag(), r.homeofficeHoechst());
                long einzeln = fahrt + homeoffice + p.weitereWerbungskosten();
                long wk = Math.max(einzeln, r.arbeitnehmerPauschbetrag()) + p.gewerkschaft();
                long einkuenfte = Math.max(0, p.brutto() - wk);
                s.add(new Schritt(wer + "Bruttoarbeitslohn", p.brutto(), false));
                if (fahrt > 0) s.add(new Schritt(wer + "  davon Werbungskosten: Fahrten " + p.fahrtKm() + " km × " + p.fahrtTage() + " Tage × 0,38 €", fahrt, false));
                s.add(new Schritt(wer + "− Werbungskosten" + (einzeln <= r.arbeitnehmerPauschbetrag() ? " (Pauschbetrag)" : "")
                        + (p.gewerkschaft() > 0 ? " inkl. Gewerkschaft" : ""), -Math.min(wk, p.brutto()), false));
                summeEinkuenfte += einkuenfte;
                sonstigeHoechst += r.sonstigeVorsorgeArbeitnehmer();
            }
            if (p.gewinn() != 0) {
                s.add(new Schritt(wer + "Gewinn aus Selbstständigkeit (EÜR)", p.gewinn(), false));
                summeEinkuenfte += p.gewinn();
                if (!p.arbeitnehmer()) sonstigeHoechst += 2_800_00;
            }
            if (p.lohnersatz() > 0) {
                long unverbraucht = p.arbeitnehmer() ? Math.max(0, r.arbeitnehmerPauschbetrag() - p.brutto()) : r.arbeitnehmerPauschbetrag();
                lohnersatzPv += Math.max(0, p.lohnersatz() - unverbraucht);
            }
            rvAn += p.rvArbeitnehmer();
            rvAg += p.rvArbeitgeber();
            kv += p.kv();
            pv += p.pv();
            av += p.av();
            gezahlt += p.lohnsteuer() + p.soli();
        }
        summeEinkuenfte = Math.max(0, summeEinkuenfte);
        s.add(new Schritt(vor + "Summe der Einkünfte", summeEinkuenfte, true));

        long altersvorsorge = Math.max(0, Math.min(rvAn + rvAg, r.altersvorsorgeHoechst() * anteil) - rvAg);
        long basis = Math.round(kv * 0.96) + pv;
        long sonstige = Math.max(basis, Math.min(Math.max(sonstigeHoechst, 0), basis + av));
        long betreuung = Math.round(Math.min(a.kinderbetreuung() * 0.8, (double) r.kinderbetreuungHoechst() * a.kinder()) * haushaltsanteil);
        long pausch = r.sonderausgabenPauschbetrag() * anteil;
        // Spenden (§ 10b): höchstens 20 % des Gesamtbetrags der Einkünfte
        long spenden = Math.min(Math.round(a.spenden() * haushaltsanteil), summeEinkuenfte / 5);
        long uebrigeSonderausgaben = betreuung + spenden;
        s.add(new Schritt(vor + "− Altersvorsorge (Rentenversicherung)", -altersvorsorge, false));
        s.add(new Schritt(vor + "− Kranken-, Pflege-, Arbeitslosenversicherung", -sonstige, false));
        if (uebrigeSonderausgaben > pausch) {
            if (betreuung > 0) s.add(new Schritt(vor + "− Kinderbetreuungskosten (80 %)", -betreuung, false));
            if (spenden > 0) s.add(new Schritt(vor + "− Spenden", -spenden, false));
        } else {
            s.add(new Schritt(vor + "− Sonderausgaben-Pauschbetrag", -pausch, false));
        }
        long nachSonderausgaben = summeEinkuenfte - altersvorsorge - sonstige - Math.max(uebrigeSonderausgaben, pausch);

        // Krankheitskosten (§ 33): nur was über der zumutbaren Belastung liegt, stufenweise (BFH VI R 75/14)
        long krankheit = Math.round(a.krankheitskosten() * haushaltsanteil);
        long zumutbar = zumutbareBelastung(summeEinkuenfte, a.kinder(), anteil == 2);
        long aussergewoehnlich = Math.max(0, krankheit - zumutbar);
        if (krankheit > 0) {
            s.add(new Schritt(vor + "  Krankheitskosten " + euro(krankheit) + ", zumutbare Belastung " + euro(zumutbar), 0, false));
            s.add(new Schritt(vor + "− Außergewöhnliche Belastungen (Krankheitskosten)", -aussergewoehnlich, false));
        }
        long einkommen = Math.max(0, nachSonderausgaben - aussergewoehnlich);
        s.add(new Schritt(vor + "Einkommen", einkommen, true));

        // Kinder: bei Zusammenveranlagung volle Freibeträge, bei Einzelveranlagung je Elternteil die Hälfte
        long kfb = a.kinder() * (r.kinderfreibetrag() + r.betreuungsfreibetrag()) * (ehepaar ? anteil : 2);
        long kindergeld = Math.round(a.kindergeldMonate() * r.kindergeldMonat() * haushaltsanteil);
        long estOhne = steuer(einkommen, lohnersatzPv, anteil);
        long estMit = steuer(Math.max(0, einkommen - kfb), lohnersatzPv, anteil);
        boolean freibetragGuenstiger = a.kinder() > 0 && estOhne - estMit > kindergeld;
        long zvE = freibetragGuenstiger ? Math.max(0, einkommen - kfb) : einkommen;
        if (freibetragGuenstiger) s.add(new Schritt(vor + "− Kinderfreibeträge (günstiger als Kindergeld)", -kfb, false));
        s.add(new Schritt(vor + "zu versteuerndes Einkommen", zvE, true));
        if (lohnersatzPv > 0) s.add(new Schritt(vor + "Lohnersatzleistungen (nur für den Steuersatz)", lohnersatzPv, false));

        long est = freibetragGuenstiger ? estMit : estOhne;
        s.add(new Schritt(vor + "Einkommensteuer nach " + (anteil == 2 ? "Splittingtarif" : "Grundtarif"), est, false));
        long ermaessigung = Math.round((Math.min(a.haushaltsnah() * 0.2, r.haushaltsnahHoechst())
                + Math.min(a.handwerkerArbeitskosten() * 0.2, r.handwerkerHoechst())) * haushaltsanteil);
        // Parteispenden (§ 34g): 50 %, höchstens 1 650 € (zusammen 3 300 €) – vor § 35a
        long partei = Math.min(Math.round(a.parteispenden() * haushaltsanteil * 0.5), r.parteispendenHoechst() * anteil);
        partei = Math.min(partei, est);
        if (partei > 0) s.add(new Schritt(vor + "− Parteispenden (§ 34g, 50 %)", -partei, false));
        ermaessigung = Math.min(ermaessigung, est - partei);
        if (ermaessigung > 0) s.add(new Schritt(vor + "− Haushaltsnahe Dienstleistungen / Handwerker (§ 35a)", -ermaessigung, false));
        ermaessigung += partei;
        long festzusetzen = est - ermaessigung;
        if (freibetragGuenstiger) {
            s.add(new Schritt(vor + "+ Kindergeld (wegen Kinderfreibetrag)", kindergeld, false));
            festzusetzen += kindergeld;
        }
        s.add(new Schritt(vor + "festzusetzende Einkommensteuer", festzusetzen, true));

        // Soli-Bemessungsgrundlage immer mit Kinderfreibeträgen (§ 3 Abs. 2 SolZG)
        long soliBasis = Math.max(0, (a.kinder() > 0 ? estMit : est) - ermaessigung);
        long soli = soli(soliBasis, r.soliFreigrenze() * anteil);
        s.add(new Schritt(vor + "Solidaritätszuschlag", soli, false));
        s.add(new Schritt(vor + "− bereits gezahlt (Lohnsteuer + Soli)", -gezahlt, false));
        long erstattung = gezahlt - festzusetzen - soli;
        s.add(new Schritt(vor + (erstattung >= 0 ? "voraussichtliche Erstattung" : "voraussichtliche Nachzahlung"), Math.abs(erstattung), true));
        return new Ergebnis(art, s, festzusetzen, soli, gezahlt, erstattung, freibetragGuenstiger);
    }

    /** § 33 Abs. 3 EStG, stufenweise berechnet. */
    public static long zumutbareBelastung(long gesamtbetragCent, int kinder, boolean splitting) {
        double[] satz = kinder >= 3 ? new double[]{1, 1, 2} : kinder >= 1 ? new double[]{2, 3, 4}
                : splitting ? new double[]{4, 5, 6} : new double[]{5, 6, 7};
        long g = Math.max(0, gesamtbetragCent);
        long stufe1 = Math.min(g, 15_340_00), stufe2 = Math.max(0, Math.min(g, 51_130_00) - 15_340_00), stufe3 = Math.max(0, g - 51_130_00);
        return Math.round((stufe1 * satz[0] + stufe2 * satz[1] + stufe3 * satz[2]) / 100);
    }

    private static String euro(long cent) {
        return String.format(java.util.Locale.GERMANY, "%,.2f €", cent / 100.0);
    }

    /** Einkommensteuer in Cent, mit Splitting (anteil 2) und Progressionsvorbehalt (§ 32b). */
    long steuer(long zvECent, long progressionCent, int anteil) {
        long zvE = zvECent / 100;
        long mitPv = (zvECent + progressionCent) / 100;
        if (progressionCent <= 0 || mitPv <= 0) return tarifEuro(zvE, anteil) * 100;
        double satz = (double) tarifEuro(mitPv, anteil) / mitPv;
        return (long) Math.floor(zvE * satz) * 100;
    }

    long tarifEuro(long zvEEuro, int anteil) {
        return anteil == 2 ? 2 * r.tarif(zvEEuro / 2) : r.tarif(zvEEuro);
    }

    /** § 4 SolZG: 5,5 %, höchstens 11,9 % des Betrags über der Freigrenze. */
    static long soli(long estCent, long freigrenzeCent) {
        if (estCent <= freigrenzeCent) return 0;
        return Math.round(Math.min(estCent * 0.055, (estCent - freigrenzeCent) * 0.119));
    }
}
