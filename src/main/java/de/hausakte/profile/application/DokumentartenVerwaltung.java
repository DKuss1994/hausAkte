package de.hausakte.profile.application;

import de.hausakte.profile.Dokumentart;
import de.hausakte.profile.Dokumentartenkatalog;
import de.hausakte.profile.domain.Dokumentarten;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Dokumentarten als YAML: beim ersten Start die Standardliste, danach in der Oberfläche bearbeitbar. */
public class DokumentartenVerwaltung implements Dokumentartenkatalog {

    private final DokumentartenSpeicher speicher;
    private final YamlLeser leser;
    private final Supplier<String> standard;
    private volatile Dokumentarten aktuell;

    public DokumentartenVerwaltung(DokumentartenSpeicher speicher, YamlLeser leser, Supplier<String> standard) {
        this.speicher = speicher;
        this.leser = leser;
        this.standard = standard;
    }

    public String yaml() {
        return speicher.laden().orElseGet(standard);
    }

    /** Prüft und speichert; bei Fehlern bleibt alles beim Alten. */
    public void speichern(String yaml) {
        Dokumentarten neu = new Dokumentarten(leser.lesen(yaml));
        speicher.speichern(yaml);
        aktuell = neu;
    }

    @Override
    public List<Dokumentart> alle() {
        return arten().alle();
    }

    @Override
    public Optional<Dokumentart> finde(String schluessel) {
        return arten().finde(schluessel);
    }

    private Dokumentarten arten() {
        if (aktuell == null) aktuell = new Dokumentarten(leser.lesen(yaml()));
        return aktuell;
    }
}
