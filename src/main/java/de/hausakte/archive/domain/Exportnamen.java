package de.hausakte.archive.domain;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Sichere, eindeutige Dateinamen für ZIP-Exporte (Ordner/…/JJJJ-MM-TT Titel.endung). */
public final class Exportnamen {

    private final Set<String> vergeben = new HashSet<>();

    public static String sicher(String s) {
        String t = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        if (t.isEmpty() || t.chars().allMatch(c -> c == '.')) return "_";
        return t.length() > 80 ? t.substring(0, 80).strip() : t;
    }

    public static String endung(String pfad) {
        String name = pfad.substring(pfad.lastIndexOf('/') + 1);
        int punkt = name.lastIndexOf('.');
        return punkt > 0 ? name.substring(punkt) : "";
    }

    public String datei(List<String> ordner, LocalDate datum, String titel, String endung) {
        String pfad = ordner.stream().map(Exportnamen::sicher).map(o -> o + "/").collect(Collectors.joining());
        String basis = pfad + datum + " " + sicher(titel);
        String name = basis + endung;
        for (int i = 2; !vergeben.add(name); i++) name = basis + " (" + i + ")" + endung;
        return name;
    }
}
