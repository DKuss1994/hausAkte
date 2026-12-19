package de.hausakte.steuer.domain;

import java.util.List;

/**
 * Alle Angaben für eine Steuerschätzung eines Jahres. Geldbeträge in Cent.
 *
 * @param partner        ein oder zwei Steuerpflichtige (bei Ehepaaren beide)
 * @param kinder         Zahl der Kinder (bei beiden Ehegatten berücksichtigt)
 * @param kindergeldMonate Monate mit Kindergeld, über alle Kinder zusammen
 */
public record Angaben(int jahr, List<Person> partner, int kinder, int kindergeldMonate, long kinderbetreuung,
                      long haushaltsnah, long handwerkerArbeitskosten, long krankheitskosten, long spenden, long parteispenden) {

    public Angaben {
        partner = List.copyOf(partner);
        if (partner.isEmpty() || partner.size() > 2) throw new IllegalArgumentException("Ein oder zwei Steuerpflichtige.");
    }

    /**
     * Angaben eines Steuerpflichtigen.
     *
     * @param lohnersatz      steuerfreie Lohnersatzleistungen mit Progressionsvorbehalt (Elterngeld, Krankengeld …)
     * @param gewinn          Gewinn aus selbstständiger Tätigkeit / Gewerbe (EÜR), kann negativ sein
     * @param fahrtKm         einfache Entfernung Wohnung – erste Tätigkeitsstätte in vollen km
     */
    public record Person(String name, long brutto, long lohnsteuer, long soli, long rvArbeitnehmer, long rvArbeitgeber,
                         long kv, long pv, long av, long lohnersatz, long gewinn, int fahrtKm, int fahrtTage,
                         int homeofficeTage, long gewerkschaft, long weitereWerbungskosten) {

        public static Person leer(String name) {
            return new Person(name, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }

        boolean arbeitnehmer() {
            return brutto > 0;
        }
    }
}
