package de.hausakte.archive.domain;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OrdnerId;

import java.text.Collator;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Baum über alles im System – nach Ordnern, nach Dokumentart oder nach Zeit – und Inventarliste als CSV/Markdown. */
public final class Uebersicht {

    public static final String UNSORTIERT = "Noch nicht einsortiert";
    public static final String UNERKANNT = "Noch nicht erkannt";
    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Collator DEUTSCH = Collator.getInstance(Locale.GERMANY);
    private static final Comparator<Eintrag> NEUESTE_ZUERST =
            Comparator.comparing(Eintrag::datum, Comparator.nullsLast(Comparator.reverseOrder()));

    public record Eintrag(DokumentId id, String titel, OrdnerId ordner, String art, String artName, String person, LocalDate datum,
                          boolean offeneKlaerung) {
    }

    /** @param schluessel Ordner-ID, Art oder Jahr/Monat – für Links */
    public record Knoten(String name, String schluessel, List<Knoten> kinder, List<Eintrag> dokumente, int anzahl, int klaerungen,
                         LocalDate neuestes) {

        static Knoten aus(String name, String schluessel, List<Knoten> kinder, List<Eintrag> dokumente) {
            var sortiert = dokumente.stream().sorted(NEUESTE_ZUERST).toList();
            int anzahl = sortiert.size() + kinder.stream().mapToInt(Knoten::anzahl).sum();
            int klaerungen = (int) sortiert.stream().filter(Eintrag::offeneKlaerung).count()
                    + kinder.stream().mapToInt(Knoten::klaerungen).sum();
            LocalDate neuestes = java.util.stream.Stream.concat(sortiert.stream().map(Eintrag::datum),
                    kinder.stream().map(Knoten::neuestes)).filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null);
            return new Knoten(name, schluessel, kinder, sortiert, anzahl, klaerungen, neuestes);
        }
    }

    private Uebersicht() {
    }

    public static List<Knoten> nachOrdnern(Ordnerbaum baum, List<Eintrag> dokumente) {
        Map<OrdnerId, List<Eintrag>> jeOrdner = dokumente.stream().filter(d -> d.ordner() != null)
                .collect(Collectors.groupingBy(Eintrag::ordner));
        var wurzeln = new ArrayList<Knoten>();
        for (Ordner o : baum.kinder(null)) wurzeln.add(ordnerKnoten(baum, o, jeOrdner));
        var ohne = dokumente.stream().filter(d -> d.ordner() == null).toList();
        if (!ohne.isEmpty()) wurzeln.add(Knoten.aus(UNSORTIERT, "", List.of(), ohne));
        return wurzeln;
    }

    private static Knoten ordnerKnoten(Ordnerbaum baum, Ordner o, Map<OrdnerId, List<Eintrag>> jeOrdner) {
        var kinder = baum.kinder(o.id()).stream().map(k -> ordnerKnoten(baum, k, jeOrdner)).toList();
        return Knoten.aus(o.name(), o.id().toString(), kinder, jeOrdner.getOrDefault(o.id(), List.of()));
    }

    public static List<Knoten> nachArt(List<Eintrag> dokumente) {
        Map<String, List<Eintrag>> jeArt = dokumente.stream()
                .collect(Collectors.groupingBy(d -> d.artName() == null ? UNERKANNT : d.artName()));
        return jeArt.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, List<Eintrag>> e) -> e.getKey().equals(UNERKANNT))
                        .thenComparing(Map.Entry::getKey, DEUTSCH))
                .map(e -> Knoten.aus(e.getKey(), e.getValue().getFirst().art() == null ? "" : e.getValue().getFirst().art(),
                        gruppiere(e.getValue(), d -> d.datum().getYear(), String::valueOf, x -> List.of()), List.of()))
                .toList();
    }

    public static List<Knoten> nachZeit(List<Eintrag> dokumente) {
        return gruppiere(dokumente, d -> d.datum().getYear(), String::valueOf,
                jahr -> gruppiere(jahr, d -> d.datum().getMonthValue(),
                        m -> Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN), x -> List.of()));
    }

    /** Gruppiert absteigend (neueste Gruppe zuerst); {@code unter} bildet Untergruppen, sonst hängen die Dokumente direkt dran. */
    private static List<Knoten> gruppiere(List<Eintrag> dokumente, Function<Eintrag, Integer> schluessel,
                                          Function<Integer, String> name, Function<List<Eintrag>, List<Knoten>> unter) {
        var gruppen = new TreeMap<Integer, List<Eintrag>>(Comparator.reverseOrder());
        dokumente.stream().filter(d -> d.datum() != null).forEach(d -> gruppen.computeIfAbsent(schluessel.apply(d), k -> new ArrayList<>()).add(d));
        return gruppen.entrySet().stream().map(e -> {
            var kinder = unter.apply(e.getValue());
            return Knoten.aus(name.apply(e.getKey()), String.valueOf(e.getKey()), kinder, kinder.isEmpty() ? e.getValue() : List.of());
        }).toList();
    }

    public static String alsCsv(Ordnerbaum baum, List<Eintrag> dokumente) {
        var sb = new StringBuilder("pfad;titel;dokumentart;person;datum\r\n");
        dokumente.stream()
                .map(d -> List.of(d.ordner() == null ? UNSORTIERT : baum.pfad(d.ordner()), leer(d.titel()), leer(d.artName()),
                        leer(d.person()), d.datum() == null ? "" : TAG.format(d.datum())))
                .sorted(Comparator.comparing((List<String> z) -> z.get(0), DEUTSCH).thenComparing(z -> z.get(1), DEUTSCH))
                .forEach(z -> sb.append(z.stream().map(Uebersicht::feld).collect(Collectors.joining(";"))).append("\r\n"));
        return sb.toString();
    }

    public static String alsMarkdown(List<Knoten> wurzeln) {
        var sb = new StringBuilder("# hausAkte – Inventar\n\n");
        wurzeln.forEach(k -> markdown(sb, k, 0));
        return sb.toString();
    }

    private static void markdown(StringBuilder sb, Knoten k, int tiefe) {
        String einzug = "  ".repeat(tiefe);
        sb.append(einzug).append("- **").append(k.name()).append("** (").append(k.anzahl()).append(")\n");
        k.kinder().forEach(kind -> markdown(sb, kind, tiefe + 1));
        for (Eintrag d : k.dokumente()) {
            sb.append(einzug).append("  - ").append(d.titel()).append(d.datum() == null ? "" : " (" + TAG.format(d.datum()) + ")").append('\n');
        }
    }

    private static String leer(String s) {
        return s == null ? "" : s;
    }

    private static String feld(String s) {
        return s.contains(";") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
