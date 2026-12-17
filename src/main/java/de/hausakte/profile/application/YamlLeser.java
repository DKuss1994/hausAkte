package de.hausakte.profile.application;

import de.hausakte.profile.Dokumentart;

import java.util.List;

@FunctionalInterface
public interface YamlLeser {
    /** @throws de.hausakte.profile.domain.ProfilFehler bei ungültigem YAML */
    List<Dokumentart> lesen(String yaml);
}
