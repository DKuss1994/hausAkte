# ADR-0011: Dienstplan in den Familienkalender per .ics-Datei
Status: angenommen · 15.12.2026 (Testdatei von Daniel in FamilyWall bestätigt)

## Kontext
Daniel will die Schichten in seine Familienkalender-App (Android) übernehmen.
Ein abonnierbarer Kalender-Link (webcal) funktioniert hier nicht: Google & Co. rufen Abos von **ihren** Servern ab,
die das Heimnetz nicht erreichen – und die Daten würden dabei das Haus verlassen.

## Entscheidung
- Export als **.ics-Datei** (RFC 5545) zum Herunterladen bzw. Teilen auf dem Handy, zusätzlich CSV.
- Jede Schicht bekommt eine **stabile UID** (`<Datum>-<Personen-ID>@hausakte`). Wird ein „vorläufiger“ Plan später
  neu gescannt, aktualisiert ein erneuter Import die Termine, statt sie zu verdoppeln (sofern die App UIDs beachtet).
- Zeitzone `Europe/Berlin` (VTIMEZONE eingebettet), Nachtschichten enden am Folgetag.
- Standard: nur Dienste mit Arbeitszeit; Urlaub optional als ganztägiger Termin; Freiwünsche nicht.
- Titel z. B. „Spät 14:30–00:00 (NORD Leitstelle)“, Beschreibung mit Stunden, Pause und Bemerkung.
