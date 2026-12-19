# Steuer – Regeln für hausAkte

Grundlage für die Steuer-Funktion (Ausfüllhilfe, später Übermittlung über ERiC). Hier steht **nur, was für diesen Haushalt
gebraucht wird** – kein vollständiges Steuerrecht.

## Aufbau

| Datei | Inhalt |
|---|---|
| `README.md` | Aufbau, Grundsätze, jährlicher Ablauf, Archiv |
| `2026.md` | Alle Regeln und Beträge für den Veranlagungszeitraum 2026, jeweils mit Quelle und Rechenbeispiel |
| `2027.md` … | je Jahr eine neue Datei (Kopie des Vorjahres, dann angepasst) |
| `archiv/` | abgeschlossene Jahre (unverändert, schreibgeschützt) |

## Grundsätze

1. **Jeder Wert hat eine Quelle** – Paragraf und, wo möglich, amtliche Fundstelle (Gesetzestext auf gesetze-im-internet.de,
   BGBl., BMF-Schreiben). Werte, die nur aus Ratgeberseiten stammen, sind mit **(prüfen)** markiert, bis sie gegen den
   Gesetzestext geprüft sind.
2. **Jede Regel hat ein Rechenbeispiel.** Die Beispiele werden zu automatischen Tests (`SteuerRegeln2026Test` o. ä.).
3. **Ein Jahr – eine Datei.** Regeln eines Jahres werden nach dessen Abschluss nicht mehr geändert. Die App rechnet ein Jahr
   immer mit den Regeln genau dieses Jahres (wichtig bei Nachfragen, Einspruch, Änderungsbescheid).
4. **Die App rechnet, der Mensch entscheidet.** Ergebnisse sind Schätzungen und Ausfüllhilfen, keine Steuerberatung.
   Verbindlich ist der Steuerbescheid.
5. **Nicht abgedeckt** (dann Steuerberater oder Hand): Vermietung und Verpachtung, Kapitalerträge über den
   Sparer-Pauschbetrag hinaus bzw. ausländische Kapitalerträge, Auslandseinkünfte, Gewinnermittlung durch Bilanz,
   Gewerbesteuer über den Freibetrag hinaus, Verlustvorträge, Immobilienverkäufe, Kryptowährungen.

## Jährlicher Ablauf (geplant)

Im **Januar** prüft die App automatisch:

1. **Gesetzestexte**: EStG, SolZG, AO und UStG als XML von gesetze-im-internet.de laden und mit dem gespeicherten Stand
   vergleichen. Geänderte Paragrafen, die in der aktuellen Jahresdatei vorkommen (z. B. § 32a, § 9, § 10, § 35a), werden
   auf der Startseite gemeldet: „Steuerrecht 2027: § 32a und § 9 geändert – bitte Regeln prüfen“.
2. **ERiC**: Neue ERiC-Version für das Jahr vorhanden? (Formularfelder und Plausibilitätsprüfungen der Finanzverwaltung.)
3. **Gegenprobe**: Die Beispielrechnungen der neuen Jahresdatei werden mit dem amtlichen Rechner des BMF
   (bmf-steuerrechner.de) verglichen.

Angepasst wird **nie automatisch**: neue Jahresdatei anlegen (Kopie des Vorjahres), Änderungen einarbeiten, Quellen
eintragen, Tests anpassen, prüfen lassen.

## Archiv und Löschen

- Abgeschlossene Jahre (Erklärung abgegeben, Bescheid da) wandern nach `archiv/` und sind in der App nur noch lesbar.
- **Nicht nach zwei Jahren löschen.** Ein Bescheid kann in der Regel **4 Jahre** lang geändert werden
  (Festsetzungsfrist, § 169 AO), in Sonderfällen länger. Für Jahre mit Selbstständigkeit gelten
  Aufbewahrungspflichten: Bücher und Aufzeichnungen 10 Jahre, Buchungsbelege 8 Jahre, Geschäftsbriefe 6 Jahre
  (§ 147 Abs. 3 AO).
- Die App weist auf Jahre hin, die gelöscht werden *könnten*; gelöscht wird nur von Hand.
