package de.hausakte.profile;

import java.util.List;
import java.util.Optional;

/** Öffentliche Schnittstelle des Moduls profile. */
public interface Dokumentartenkatalog {

    List<Dokumentart> alle();

    Optional<Dokumentart> finde(String schluessel);
}
