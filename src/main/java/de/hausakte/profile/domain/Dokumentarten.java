package de.hausakte.profile.domain;

import de.hausakte.profile.Dokumentart;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Geprüfte Liste aller Dokumentarten. „Sonstiges“ gibt es immer. */
public final class Dokumentarten {

    public static final String SONSTIGES = "sonstiges";
    private static final Pattern SCHLUESSEL = Pattern.compile("[a-z0-9-]{2,40}");

    private final List<Dokumentart> arten;

    public Dokumentarten(List<Dokumentart> arten) {
        var liste = new ArrayList<Dokumentart>();
        var schluessel = new HashSet<String>();
        for (Dokumentart a : arten) {
            if (a.schluessel() == null || !SCHLUESSEL.matcher(a.schluessel()).matches()) {
                throw new ProfilFehler("Ungültiger Schlüssel „" + a.schluessel() + "“ – erlaubt sind a–z, 0–9 und Bindestrich.");
            }
            if (!schluessel.add(a.schluessel())) throw new ProfilFehler("Den Schlüssel „" + a.schluessel() + "“ gibt es doppelt.");
            if (a.name() == null || a.name().isBlank()) throw new ProfilFehler("Bei „" + a.schluessel() + "“ fehlt der Name.");
            if (!a.kannWeg() && (a.ziel() == null || a.ziel().isBlank())) {
                throw new ProfilFehler("Bei „" + a.schluessel() + "“ fehlt der Zielordner (ziel).");
            }
            liste.add(a);
        }
        if (!schluessel.contains(SONSTIGES)) {
            liste.add(new Dokumentart(SONSTIGES, "Sonstiges", List.of(), List.of(), "{person}/Sonstiges", false, null));
        }
        this.arten = List.copyOf(liste);
    }

    public List<Dokumentart> alle() {
        return arten;
    }

    public Optional<Dokumentart> finde(String schluessel) {
        return arten.stream().filter(a -> a.schluessel().equals(schluessel)).findFirst();
    }
}
