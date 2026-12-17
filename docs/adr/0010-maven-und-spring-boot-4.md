# ADR-0010: Maven statt Gradle, Spring Boot 4.2 statt 3
Status: angenommen · 15.12.2026 (Abweichung von der Vorgabe „Spring Boot 3“)

## Entscheidung
- **Maven (mit Wrapper)**: Maven 3.9/3.10 und ein gefülltes `~/.m2` sind schon auf dem Rechner, kein Gradle-Daemon
  nötig (spart RAM beim Bauen neben Ollama).
- **Spring Boot 4.2** mit Spring Modulith 2.2, Flyway, Testcontainers 2.
  Grund: Die 3.x-Linie hat mit 3.5.16 (Juni 2026) ihre letzte freie Version bekommen. Ein neues, langlebiges Projekt
  sollte nicht auf einer Version ohne Sicherheitsupdates starten. Java bleibt 21.
