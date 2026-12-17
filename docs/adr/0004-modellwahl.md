# ADR-0004: Modellwahl für 4 GB VRAM / 7 GB RAM
Status: vorgeschlagen · 15.12.2026

## Entscheidung
Text: `qwen3:8b` (Q4_K_M), Fallback `qwen2.5:7b-instruct` (vorhanden). Vision zum Nachprüfen unsicherer
Tabellenzellen: `qwen2.5vl:3b`. Strukturierte Ausgabe über JSON-Schema (`format`), Temperatur 0, danach
Validierung im Domänenkern. Immer nur ein Modell geladen.

Die Wahl ist Konfiguration (`ablage.llm.text-modell`, `ablage.llm.vision-modell`). Eine Benchmark-Task über die
Golden-File-Suite vergleicht Kandidaten; vor dem Download wird die aktuelle Ollama-Library geprüft.

## Begründung
Qwen-Modelle sind in Deutsch und JSON-Ausgabe stark und in dieser Größe verfügbar. Größere Modelle (12–14B)
passen erst nach einer RAM-Aufrüstung sinnvoll. Tabellen werden primär geometrisch (OCR-Koordinaten + OpenCV)
gelesen; das LLM ist Prüfer, nicht Hauptquelle.
