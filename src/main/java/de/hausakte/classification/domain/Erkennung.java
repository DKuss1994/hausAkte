package de.hausakte.classification.domain;

import de.hausakte.identity.PersonId;
import de.hausakte.profile.Dokumentart;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Fügt Art- und Personenerkennung zu einer Entscheidung zusammen: einsortieren, bestätigen lassen oder nachfragen. */
public final class Erkennung {

    private Erkennung() {
    }

    public static Entscheidung entscheide(ArtErgebnis art, PersonErgebnis person, List<Dokumentart> arten,
                                         List<PersonMerkmale> personen) {
        Map<String, Dokumentart> nachSchluessel = arten.stream().collect(Collectors.toMap(Dokumentart::schluessel, Function.identity()));
        ArtKandidat beste = art.beste();
        Dokumentart dokumentart = nachSchluessel.get(beste.art());
        var gruende = new ArrayList<>(beste.gruende());
        PersonKandidat erkannt = person.beste();
        if (erkannt != null) gruende.addAll(erkannt.gruende());

        PersonId haupt = null;
        var zugeordnet = new HashSet<PersonId>();
        Konfidenz personKonfidenz;
        if (dokumentart != null && dokumentart.kannWeg()) {
            personKonfidenz = Konfidenz.VOLL; // Werbung: Person egal
        } else if (dokumentart != null && dokumentart.standardPerson() != null) {
            haupt = personen.stream().filter(p -> p.name().equalsIgnoreCase(dokumentart.standardPerson()))
                    .map(PersonMerkmale::person).findFirst().orElse(null);
            if (haupt != null) zugeordnet.add(haupt);
            if (erkannt != null && person.konfidenz().wert() >= Konfidenz.BESTAETIGEN) zugeordnet.add(erkannt.person());
            personKonfidenz = haupt != null ? Konfidenz.VOLL : person.konfidenz();
        } else {
            personKonfidenz = person.konfidenz();
            if (erkannt != null && personKonfidenz.wert() >= Konfidenz.BESTAETIGEN) {
                haupt = erkannt.person();
                zugeordnet.add(haupt);
            }
        }

        Konfidenz gesamt = Konfidenz.min(art.konfidenz(), personKonfidenz);
        Konfidenz.Stufe stufe = gesamt.stufe();
        String frage = null;
        var vorschlaege = new ArrayList<Vorschlag>();
        if (stufe == Konfidenz.Stufe.KLAEREN) {
            if (art.konfidenz().wert() < Konfidenz.BESTAETIGEN) {
                var moeglich = art.kandidaten().stream().filter(k -> k.punkte() > 0).limit(3).toList();
                for (ArtKandidat k : moeglich) {
                    vorschlaege.add(new Vorschlag(k.art(), haupt, name(nachSchluessel, k.art())));
                }
                frage = switch (moeglich.size()) {
                    case 0 -> "Was ist das für ein Dokument?";
                    case 1 -> "Ist das: " + name(nachSchluessel, moeglich.getFirst().art()) + "?";
                    default -> "Was ist das: " + moeglich.stream().map(k -> name(nachSchluessel, k.art()))
                            .collect(Collectors.joining(" oder ")) + "?";
                };
            } else {
                for (PersonMerkmale p : personen) vorschlaege.add(new Vorschlag(beste.art(), p.person(), p.name()));
                frage = "Wem gehört das? (" + name(nachSchluessel, beste.art()) + ")";
            }
        }
        return new Entscheidung(stufe, beste.art(), haupt, zugeordnet, gesamt, frage, vorschlaege, gruende);
    }

    private static String name(Map<String, Dokumentart> arten, String schluessel) {
        Dokumentart a = arten.get(schluessel);
        return a == null ? schluessel : a.name();
    }
}
