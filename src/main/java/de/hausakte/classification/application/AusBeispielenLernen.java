package de.hausakte.classification.application;

import de.hausakte.classification.domain.Absender;
import de.hausakte.classification.domain.ArtErgebnis;
import de.hausakte.classification.domain.ArtErkennung;
import de.hausakte.classification.domain.PersonErgebnis;
import de.hausakte.classification.domain.PersonErkennung;
import de.hausakte.identity.PersonId;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stufe 2 der Erkennung: was aus von Hand bestätigten Dokumenten folgt.
 * <ul>
 *   <li><b>Bekannter Absender</b> – ein Kennzeichen (Domain, IBAN, Steuernummer, Telefon), das bisher nur bei einer Art vorkam.
 *       Kommt es bei verschiedenen Arten vor (z. B. die eigene IBAN), zählt es nicht.</li>
 *   <li><b>Ähnliche Dokumente</b> – die ähnlichsten bestätigten Dokumente stimmen ab; seltene Wörter zählen mehr als häufige.</li>
 * </ul>
 * Was nur auf einem einzigen Beispiel beruht, bekommt höchstens so viele Punkte, dass es allein nie automatisch einsortiert.
 */
public final class AusBeispielenLernen {

    static final double MIN_AEHNLICHKEIT = 0.3;
    static final double NAH_AM_BESTEN = 0.8;
    static final int NACHBARN = 3;
    static final double HOECHSTENS_EIN_BEISPIEL = 2, HOECHSTENS = 4;
    /** Ähnliche Briefe betreffen oft verschiedene Familienmitglieder: ein einzelnes Beispiel entscheidet nur einen Gleichstand. */
    static final double PERSON_EIN_BEISPIEL = 1;

    /** Ab so vielen verschiedenen Arten gilt ein Kennzeichen als allgemein – eure eigene IBAN steht in Briefen aller Art. */
    static final int ALLGEMEIN_AB_ARTEN = 3;

    private AusBeispielenLernen() {
    }

    /** Kennzeichen, die in Dokumenten von mindestens {@value #ALLGEMEIN_AB_ARTEN} verschiedenen Arten vorkommen. */
    public static Set<String> allgemeineKennzeichen(java.util.Collection<? extends Map.Entry<String, Set<String>>> artUndKennzeichen) {
        Map<String, Set<String>> arten = new HashMap<>();
        for (var e : artUndKennzeichen) {
            for (String k : e.getValue()) arten.computeIfAbsent(k, x -> new HashSet<>()).add(e.getKey());
        }
        return arten.entrySet().stream().filter(e -> e.getValue().size() >= ALLGEMEIN_AB_ARTEN).map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Die Beispiele ohne allgemeine Kennzeichen – diese zählen dann nirgends als bekannter Absender. */
    public static List<Lernbeispiel> ohne(List<Lernbeispiel> beispiele, Set<String> allgemein) {
        if (allgemein.isEmpty()) return beispiele;
        return beispiele.stream().map(b -> {
            if (b.absender().stream().noneMatch(allgemein::contains)) return b;
            var rest = new HashSet<>(b.absender());
            rest.removeAll(allgemein);
            return new Lernbeispiel(b.quelle(), b.art(), b.text(), b.person(), rest);
        }).toList();
    }

    /** Ein ähnliches bestätigtes Dokument und wie ähnlich es ist (0–1). */
    public record Treffer(Lernbeispiel beispiel, double aehnlichkeit) {
    }

    public static ArtErgebnis art(ArtErgebnis regeln, String text, List<Lernbeispiel> beispiele) {
        Map<String, Double> punkte = new HashMap<>();
        Map<String, Set<String>> stuetzen = new HashMap<>(); // Art → Quellen der Beispiele, die dafür sprechen
        Map<String, List<String>> gruende = new LinkedHashMap<>();

        absender(text, beispiele).ifPresent(a -> {
            punkte.merge(a.art(), a.beispiele().size() >= 2 ? 3.0 : 2.0, Double::sum);
            stuetzen.computeIfAbsent(a.art(), x -> new HashSet<>()).addAll(a.beispiele());
            gruende.computeIfAbsent(a.art(), x -> new ArrayList<>()).add("bekannter Absender (" + a.kennzeichen() + ")");
        });
        for (Treffer t : nachbarn(text, beispiele)) {
            String art = t.beispiel().art();
            punkte.merge(art, 3 * t.aehnlichkeit(), Double::sum);
            stuetzen.computeIfAbsent(art, x -> new HashSet<>()).add(t.beispiel().quelle());
            var g = gruende.computeIfAbsent(art, x -> new ArrayList<>());
            if (g.stream().noneMatch(s -> s.startsWith("ähnlich"))) g.add("ähnlich wie bestätigte Dokumente");
        }

        ArtErgebnis ergebnis = regeln;
        for (var e : punkte.entrySet()) {
            double grenze = stuetzen.get(e.getKey()).size() >= 2 ? HOECHSTENS : HOECHSTENS_EIN_BEISPIEL;
            double p = Math.round(Math.min(grenze, e.getValue()) * 100) / 100.0;
            ergebnis = ArtErkennung.plus(ergebnis, e.getKey(), p, String.join(", ", gruende.get(e.getKey())) + " (+" + p + ")");
        }
        return ergebnis;
    }

    /** Person aus bekanntem Absender und ähnlichen Dokumenten – nur wenn diese sich über die Person einig sind. */
    public static PersonErgebnis person(PersonErgebnis regeln, String text, List<Lernbeispiel> beispiele) {
        PersonId person = null;
        double punkte = 0;
        var stuetzen = new HashSet<String>();
        var gruende = new ArrayList<String>();
        for (String k : Absender.kennzeichen(text)) {
            var mit = beispiele.stream().filter(b -> b.absender().contains(k) && b.person() != null).toList();
            Set<PersonId> personen = mit.stream().map(Lernbeispiel::person).collect(Collectors.toSet());
            if (personen.size() != 1) continue;
            PersonId p = personen.iterator().next();
            if (person != null && !person.equals(p)) return regeln; // widersprüchlich
            if (person == null) {
                punkte += mit.size() >= 2 ? 3 : 2;
                gruende.add("bekannter Absender (" + k + ")");
            }
            person = p;
            mit.forEach(b -> stuetzen.add(b.quelle()));
        }
        var nachbarn = nachbarn(text, beispiele).stream().filter(t -> t.beispiel().person() != null).toList();
        Set<PersonId> personen = nachbarn.stream().map(t -> t.beispiel().person()).collect(Collectors.toSet());
        if (personen.size() == 1 && (person == null || personen.contains(person))) {
            person = personen.iterator().next();
            punkte += 3 * nachbarn.stream().mapToDouble(Treffer::aehnlichkeit).sum();
            nachbarn.forEach(t -> stuetzen.add(t.beispiel().quelle()));
            gruende.add("wie bei ähnlichen bestätigten Dokumenten");
        } else if (personen.size() > 1) {
            return regeln; // ähnliche Dokumente gehören verschiedenen Personen
        }
        if (person == null) return regeln;
        double p = Math.round(Math.min(stuetzen.size() >= 2 ? HOECHSTENS : PERSON_EIN_BEISPIEL, punkte) * 100) / 100.0;
        return PersonErkennung.plus(regeln, person, p, String.join(", ", gruende) + " (+" + p + ")");
    }

    record BekannterAbsender(String art, String kennzeichen, Set<String> beispiele) {
    }

    /** Der Absender, falls seine Kennzeichen bisher eindeutig zu einer Art gehören. */
    static java.util.Optional<BekannterAbsender> absender(String text, List<Lernbeispiel> beispiele) {
        BekannterAbsender gefunden = null;
        for (String k : Absender.kennzeichen(text)) {
            var mit = beispiele.stream().filter(b -> b.absender().contains(k)).toList();
            if (mit.isEmpty()) continue;
            Set<String> arten = mit.stream().map(Lernbeispiel::art).collect(Collectors.toSet());
            if (arten.size() > 1) continue; // bei verschiedenen Arten gesehen – kein Absender, z. B. die eigene IBAN
            String art = arten.iterator().next();
            if (gefunden != null && !gefunden.art().equals(art)) return java.util.Optional.empty(); // widersprüchlich
            Set<String> quellen = mit.stream().map(Lernbeispiel::quelle).collect(Collectors.toSet());
            if (gefunden == null || quellen.size() > gefunden.beispiele().size()) gefunden = new BekannterAbsender(art, k, quellen);
        }
        return java.util.Optional.ofNullable(gefunden);
    }

    /**
     * Die ähnlichsten bestätigten Dokumente (Kosinus über Wörter, gewichtet mit ihrer Seltenheit), höchstens drei und nur
     * solche, die fast so ähnlich sind wie das ähnlichste.
     */
    public static List<Treffer> nachbarn(String text, List<Lernbeispiel> beispiele) {
        Set<String> woerter = woerter(text);
        if (woerter.isEmpty() || beispiele.isEmpty()) return List.of();
        List<Set<String>> mengen = beispiele.stream().map(b -> woerter(b.text())).toList();
        Map<String, Integer> df = new HashMap<>();
        mengen.forEach(m -> m.forEach(w -> df.merge(w, 1, Integer::sum)));
        int n = beispiele.size();
        java.util.function.ToDoubleFunction<String> gewicht = w -> {
            double idf = Math.log(1 + (double) n / df.getOrDefault(w, 1));
            return idf * idf;
        };
        double betrag = Math.sqrt(woerter.stream().mapToDouble(gewicht).sum());
        var treffer = new ArrayList<Treffer>();
        for (int i = 0; i < n; i++) {
            Set<String> m = mengen.get(i);
            if (m.isEmpty()) continue;
            double skalar = 0;
            for (String w : woerter) if (m.contains(w)) skalar += gewicht.applyAsDouble(w);
            double wert = skalar / (betrag * Math.sqrt(m.stream().mapToDouble(gewicht).sum()));
            if (wert >= MIN_AEHNLICHKEIT) treffer.add(new Treffer(beispiele.get(i), Math.round(wert * 1000) / 1000.0));
        }
        treffer.sort(Comparator.comparingDouble(Treffer::aehnlichkeit).reversed());
        if (treffer.isEmpty()) return List.of();
        double schwelle = treffer.getFirst().aehnlichkeit() * NAH_AM_BESTEN;
        return treffer.stream().filter(t -> t.aehnlichkeit() >= schwelle).limit(NACHBARN).toList();
    }

    /** Wörter ab 4 Zeichen mit mindestens einem Buchstaben, aus dem Anfang des Textes. */
    static Set<String> woerter(String text) {
        if (text == null) return Set.of();
        String kurz = text.substring(0, Math.min(Lernbeispiel.AUSSCHNITT, text.length())).toLowerCase(Locale.GERMAN);
        return Arrays.stream(kurz.split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() >= 4 && w.chars().anyMatch(Character::isLetter)).collect(Collectors.toSet());
    }
}
