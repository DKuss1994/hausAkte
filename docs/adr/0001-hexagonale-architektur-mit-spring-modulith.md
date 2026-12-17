# ADR-0001: Hexagonale Architektur mit Spring Modulith
Status: vorgeschlagen · 15.12.2026

## Kontext
OCR, LLM, Bildverarbeitung und Speicher sollen austauschbar und im Test durch Fakes ersetzbar sein. Die Fachlogik
(Nachtschichten, Gehaltsvalidierung, Zugriffsrechte) muss schnell und ohne Infrastruktur testbar sein.

## Entscheidung
Ein Gradle-Projekt (Kotlin DSL), Pakete je Fachmodul mit `domain` / `application` / `adapter` / `api`.
Spring Modulith prüft Modulgrenzen und speichert Domain Events persistent (`event_publication`), sodass
nach einem Absturz kein Pipeline-Schritt verloren geht. ArchUnit erzwingt: Domäne ohne Spring/JPA/OpenCV/Jackson,
keine Zyklen. Build schlägt bei Verstößen fehl.

## Folgen
+ Domänentests laufen in Millisekunden. + Adapter einzeln austauschbar.
− Etwas mehr Mapping-Code (Domänenobjekt ↔ JPA-Entity). Bewusst in Kauf genommen.
