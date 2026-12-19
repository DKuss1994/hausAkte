package de.hausakte.steuer.domain;

import java.util.Map;
import java.util.Optional;

/**
 * Beträge und Tarif eines Veranlagungsjahres. Je Jahr eine Implementierung; abgeschlossene Jahre werden nie geändert.
 * Quellen und Rechenbeispiele: docs/steuer/&lt;jahr&gt;.md. Alle Geldbeträge in Cent, sofern nicht anders angegeben.
 */
public interface Steuerregeln {

    int jahr();

    /** Einkommensteuer nach Grundtarif (§ 32a Abs. 1) in vollen Euro für ein zvE in vollen Euro. */
    long tarif(long zvEEuro);

    long arbeitnehmerPauschbetrag();

    /** Cent je Entfernungskilometer. */
    long entfernungspauschaleJeKm();

    long entfernungspauschaleHoechstOhnePkw();

    long homeofficeJeTag();

    long homeofficeHoechst();

    long altersvorsorgeHoechst();

    long sonstigeVorsorgeArbeitnehmer();

    long sonderausgabenPauschbetrag();

    long kinderfreibetrag();

    long betreuungsfreibetrag();

    long kindergeldMonat();

    long kinderbetreuungHoechst();

    long soliFreigrenze();

    long haushaltsnahHoechst();

    long handwerkerHoechst();

    /** § 34g: höchstens so viel Ermäßigung je Person (bei Zusammenveranlagung doppelt). */
    long parteispendenHoechst();

    static Optional<Steuerregeln> fuer(int jahr) {
        return Optional.ofNullable(ALLE.get(jahr));
    }

    Map<Integer, Steuerregeln> ALLE = Map.of(2026, new Steuerregeln2026());
}
