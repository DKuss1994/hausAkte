package de.hausakte.profile;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Eine Dokumentart (Profil).
 *
 * @param schluessel       technischer Name, z. B. „gehaltsabrechnung“
 * @param schluesselwoerter typische Wörter/Wendungen im Text (Groß-/Kleinschreibung egal)
 * @param ausschluss       Wörter, die gegen diese Art sprechen
 * @param ziel             Zielordner-Vorlage, z. B. „{person}/Arbeit/Gehaltsabrechnungen/{jahr}“
 * @param kannWeg          Papier muss nicht aufbewahrt werden (Werbung) – wird nicht abgelegt
 * @param standardPerson   Name der Person, wenn keine erkannt wird (z. B. „Haushalt“), sonst {@code null}
 * @param steuerrelevant   gehört in die Steuer-Jahresmappe
 * @param aufbewahrungJahre Richtwert: so viele Jahre nach Ende des Dokumentjahres aufbewahren; {@code null} = dauerhaft
 */
public record Dokumentart(String schluessel, String name, List<String> schluesselwoerter, List<String> ausschluss,
                          String ziel, boolean kannWeg, String standardPerson, boolean steuerrelevant, Integer aufbewahrungJahre) {

    /** Richtwerte für private Haushalte (keine Rechtsberatung) – in der YAML mit steuer / aufbewahrung_jahre überschreibbar. */
    private static final Set<String> STEUER = Set.of("lohnsteuerbescheinigung", "finanzamt", "gehaltsabrechnung", "gesundheit",
            "kita-schule", "versicherung", "wohnen", "rechnung");
    private static final Map<String, Integer> JAHRE = Map.ofEntries(Map.entry("dienstplan", 2), Map.entry("lohnsteuerbescheinigung", 10),
            Map.entry("finanzamt", 10), Map.entry("arbeitsagentur", 10), Map.entry("behoerde", 10), Map.entry("gesundheit", 10),
            Map.entry("kita-schule", 10), Map.entry("versicherung", 10), Map.entry("wohnen", 10), Map.entry("auto", 3),
            Map.entry("bank", 10), Map.entry("vertrag", 3), Map.entry("rechnung", 2), Map.entry("werbung", 0));

    public Dokumentart {
        schluesselwoerter = schluesselwoerter == null ? List.of() : List.copyOf(schluesselwoerter);
        ausschluss = ausschluss == null ? List.of() : List.copyOf(ausschluss);
    }

    /** Mit den Richtwerten für Steuer und Aufbewahrung. */
    public Dokumentart(String schluessel, String name, List<String> schluesselwoerter, List<String> ausschluss,
                       String ziel, boolean kannWeg, String standardPerson) {
        this(schluessel, name, schluesselwoerter, ausschluss, ziel, kannWeg, standardPerson,
                standardSteuer(schluessel), standardJahre(schluessel));
    }

    public static boolean standardSteuer(String schluessel) {
        return STEUER.contains(schluessel);
    }

    public static Integer standardJahre(String schluessel) {
        return JAHRE.get(schluessel);
    }
}
