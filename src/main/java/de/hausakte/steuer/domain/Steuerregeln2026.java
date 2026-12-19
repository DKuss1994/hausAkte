package de.hausakte.steuer.domain;

/** Veranlagungszeitraum 2026 – Quellen in docs/steuer/2026.md. */
public final class Steuerregeln2026 implements Steuerregeln {

    @Override
    public int jahr() {
        return 2026;
    }

    /** § 32a Abs. 1 EStG ab VZ 2026. */
    @Override
    public long tarif(long x) {
        double s;
        if (x <= 12_348) {
            s = 0;
        } else if (x <= 17_799) {
            double y = (x - 12_348) / 10_000.0;
            s = (914.51 * y + 1_400) * y;
        } else if (x <= 69_878) {
            double z = (x - 17_799) / 10_000.0;
            s = (173.10 * z + 2_397) * z + 1_034.87;
        } else if (x <= 277_825) {
            s = 0.42 * x - 11_135.63;
        } else {
            s = 0.45 * x - 19_470.38;
        }
        return (long) Math.floor(s + 1e-9);
    }

    @Override public long arbeitnehmerPauschbetrag() { return 1_230_00; }
    @Override public long entfernungspauschaleJeKm() { return 38; }
    @Override public long entfernungspauschaleHoechstOhnePkw() { return 4_500_00; }
    @Override public long homeofficeJeTag() { return 6_00; }
    @Override public long homeofficeHoechst() { return 1_260_00; }
    @Override public long altersvorsorgeHoechst() { return 30_826_00; }
    @Override public long sonstigeVorsorgeArbeitnehmer() { return 1_900_00; }
    @Override public long sonderausgabenPauschbetrag() { return 36_00; }
    @Override public long kinderfreibetrag() { return 3_414_00; }
    @Override public long betreuungsfreibetrag() { return 1_464_00; }
    @Override public long kindergeldMonat() { return 259_00; }
    @Override public long kinderbetreuungHoechst() { return 4_800_00; }
    @Override public long soliFreigrenze() { return 20_350_00; }
    @Override public long haushaltsnahHoechst() { return 4_000_00; }
    @Override public long handwerkerHoechst() { return 1_200_00; }
    @Override public long parteispendenHoechst() { return 1_650_00; }
}
