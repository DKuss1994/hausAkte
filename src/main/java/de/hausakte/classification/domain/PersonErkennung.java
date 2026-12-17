package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erkennt die Person über ihren vollen Namen (im Anschriftfeld stärker), den Vornamen oder gelernte Nummern (OCR-Verwechslungen
 * toleriert). Schreiben an „Familie …“ oder „Eheleute …“ zählen für den Haushalt – zum Bestätigen, nie automatisch.
 */
public final class PersonErkennung {

    private PersonErkennung() {
    }

    public static PersonErgebnis erkenne(String text, List<PersonMerkmale> personen) {
        String t = Textsuche.normal(text);
        var kandidaten = new ArrayList<PersonKandidat>();
        var familie = familie(t, personen);
        if (familie != null) {
            personen.stream().filter(PersonMerkmale::haushalt).findFirst().ifPresent(h ->
                    kandidaten.add(new PersonKandidat(h.person(), 2, List.of("an die Familie: „" + familie.group().strip() + "“"))));
            t = t.substring(0, familie.start()) + " " + t.substring(familie.end()); // Namen darin zählen nicht einzeln
        }
        Set<String> token = new HashSet<>();
        for (String w : (text == null ? "" : text).split("[^\\p{L}\\p{N}]+")) if (!w.isBlank()) token.add(ocrNormal(w));

        for (PersonMerkmale p : personen) {
            if (p.haushalt()) continue;
            double punkte = 0;
            var gruende = new ArrayList<String>();
            String[] teile = Textsuche.normal(p.name()).split(" ");
            if (teile.length >= 2) {
                String vor = Pattern.quote(teile[0]), nach = Pattern.quote(teile[teile.length - 1]);
                var voll = Pattern.compile("(?<!\\p{L})(" + vor + "\\s+" + nach + "|" + nach + ",?\\s+" + vor + ")(?!\\p{L})");
                var anschrift = Pattern.compile("(?<!\\p{L})(herrn?|frau)(?!\\p{L})\\W{0,4}" + vor + "\\s+" + nach + "(?!\\p{L})");
                if (anschrift.matcher(t).find()) {
                    punkte += 6;
                    gruende.add("Anschrift „" + p.name() + "“");
                } else if (voll.matcher(t).find()) {
                    punkte += 3;
                    gruende.add("Name „" + p.name() + "“");
                } else if (Pattern.compile("(?<!\\p{L})" + vor + "(?!\\p{L})").matcher(t).find()) {
                    punkte += 1;
                    gruende.add("Vorname „" + teile[0] + "“");
                }
            }
            for (String nummer : p.nummern()) {
                if (token.contains(ocrNormal(nummer))) {
                    punkte += nummer.length() >= 5 ? 3 : 2;
                    gruende.add("Nummer „" + nummer + "“");
                }
            }
            if (punkte > 0) kandidaten.add(new PersonKandidat(p.person(), punkte, gruende));
        }
        return ergebnis(kandidaten);
    }

    /** Zusatzpunkte aus einer weiteren Stufe (z. B. bestätigte ähnliche Dokumente); die Person muss nicht im Text stehen. */
    public static PersonErgebnis plus(PersonErgebnis ergebnis, PersonId person, double punkte, String grund) {
        var neu = new ArrayList<PersonKandidat>();
        boolean gefunden = false;
        for (PersonKandidat k : ergebnis.kandidaten()) {
            if (k.person().equals(person)) {
                var g = new ArrayList<>(k.gruende());
                g.add(grund);
                neu.add(new PersonKandidat(person, k.punkte() + punkte, g));
                gefunden = true;
            } else {
                neu.add(k);
            }
        }
        if (!gefunden) neu.add(new PersonKandidat(person, punkte, List.of(grund)));
        return ergebnis(neu);
    }

    private static PersonErgebnis ergebnis(List<PersonKandidat> kandidaten) {
        var sortiert = new ArrayList<>(kandidaten);
        sortiert.sort(Comparator.comparingDouble(PersonKandidat::punkte).reversed());
        if (sortiert.isEmpty()) return new PersonErgebnis(List.of(), Konfidenz.KEINE);
        double zweite = sortiert.size() > 1 ? sortiert.get(1).punkte() : 0;
        return new PersonErgebnis(sortiert, Konfidenz.ausPunkten(sortiert.getFirst().punkte(), zweite));
    }

    /** „Familie Mustermann“, „Eheleute Daniel und Mia Mustermann“ – mit dem Familiennamen einer Person. */
    private static java.util.regex.MatchResult familie(String t, List<PersonMerkmale> personen) {
        for (PersonMerkmale p : personen) {
            if (p.haushalt()) continue;
            String[] teile = Textsuche.normal(p.name()).split(" ");
            if (teile.length < 2) continue;
            Matcher m = Pattern.compile("(?<!\\p{L})(familie|eheleute|ehepaar)(?!\\p{L})\\W{0,3}(?:[\\p{L}.&-]+[\\s,]+){0,4}?"
                    + Pattern.quote(teile[teile.length - 1]) + "(?!\\p{L})").matcher(t);
            if (m.find()) return m.toMatchResult();
        }
        return null;
    }

    /** Typische OCR-Verwechslungen angleichen: O/D/Q→0, I/L→1, S→5, B→8, Z→2, G→6. */
    static String ocrNormal(String s) {
        return s.toUpperCase(Locale.ROOT).replaceAll("[ODQ]", "0").replaceAll("[IL]", "1").replace('S', '5').replace('B', '8')
                .replace('Z', '2').replace('G', '6');
    }
}
