# ADR-0014: Eigenes Modul „dienstplan“, Plan als Aggregat in JSON, Tabelle aus OCR-Wortpositionen
Status: angenommen · 15.12.2026 (Schnitt 4)

## Entscheidung
- Statt eines allgemeinen Moduls „extraction“ bekommt jede strukturierte Dokumentart ein eigenes Fachmodul
  (`dienstplan`, später `gehalt`). Die Regeln sind sehr spezifisch; ein generisches Modul würde nur Indirektion erzeugen.
- Die Tabelle wird **geometrisch und regelbasiert** aus den OCR-Wörtern gelesen (Tesseract-Zeilen, Datumszeilen als
  Anker, bekannte Dienst-/Auftragsnamen per Tippfehler-Abstand), nicht per LLM.
- **Nie still falsch:** Jede Zeile ist entweder durch Regeln bestätigt (Uhrzeiten gültig, Pause ∈ {0, 30, 45, 60},
  Wochentag passt, Summe = Gesamtzeit, Anzahl = Arbeitstage) oder markiert. Unsichere Zellen werden ausgeschnitten und
  sechsfach nachgelesen; übernommen wird nur eine Mehrheit, die eine gültige Pause ergibt.
- Der Dienstplan wird als Ganzes (JSON, `dienstplan.daten`) gespeichert; Zeitraum und Status als Spalten.
- Korrekturen von Hand haben Vorrang und überstehen eine erneute Auswertung.

## Messung (Golden-File-Suite, echte Fotos, verkleinert auf 1659 px)
- Februar 2026: 15/17 Zeilen direkt richtig, 2 markiert, 0 still falsch.
- Dezember 2026 (dunkles Foto): 11/25 direkt richtig, 12 markiert, 2 fehlend (Plan „bitte prüfen“), 0 still falsch.
