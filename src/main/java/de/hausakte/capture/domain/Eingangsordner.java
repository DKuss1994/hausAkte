package de.hausakte.capture.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Entscheidet, welche Dateien im Eingangsordner (z. B. vom Netzwerkscanner) fertig geschrieben sind, und fasst
 * zeitlich zusammenhängende Dateien eines Scanvorgangs zu einem Stapel zusammen.
 * Eine Datei gilt als fertig, wenn ihre Größe sich seit dem letzten Blick nicht geändert hat und sie etwas älter ist.
 */
public class Eingangsordner {

    public record Datei(String name, long groesse, Instant geaendert) {
    }

    public record Stapel(List<Datei> dateien) {
    }

    static final Duration RUHEZEIT = Duration.ofSeconds(10);
    static final Duration STAPEL_LUECKE = Duration.ofSeconds(60);
    private static final Set<String> IGNORIERT = Set.of("thumbs.db", "desktop.ini");

    private final Map<String, Long> zuletztGesehen = new HashMap<>();

    public List<Stapel> bereit(List<Datei> dateien, Instant jetzt) {
        var fertig = new ArrayList<Datei>();
        var vorhanden = new HashSet<String>();
        for (Datei d : dateien) {
            if (ignorieren(d.name())) continue;
            vorhanden.add(d.name());
            Long vorher = zuletztGesehen.put(d.name(), d.groesse());
            boolean ruhig = !d.geaendert().isAfter(jetzt.minus(RUHEZEIT));
            if (vorher != null && vorher == d.groesse() && d.groesse() > 0 && ruhig) fertig.add(d);
        }
        zuletztGesehen.keySet().retainAll(vorhanden);
        fertig.sort(Comparator.comparing(Datei::geaendert).thenComparing(Datei::name));

        var stapel = new ArrayList<Stapel>();
        List<Datei> aktuell = null;
        Instant letzte = null;
        for (Datei d : fertig) {
            if (aktuell == null || Duration.between(letzte, d.geaendert()).compareTo(STAPEL_LUECKE) > 0) {
                aktuell = new ArrayList<>();
                stapel.add(new Stapel(aktuell));
            }
            aktuell.add(d);
            letzte = d.geaendert();
        }
        return stapel;
    }

    /** Nach dem Abholen vergessen (die Datei wurde gelöscht oder verschoben). */
    public void abgeholt(String name) {
        zuletztGesehen.remove(name);
    }

    static boolean ignorieren(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith(".") || n.startsWith("~") || n.endsWith(".part") || n.endsWith(".tmp") || n.endsWith(".crdownload")
                || IGNORIERT.contains(n);
    }
}
