# Buchhaltung (nebenberufliche Selbstständigkeit)

Schlanke Buchhaltung für Kleinunternehmer (§ 19 UStG) mit Gewinnermittlung durch Einnahmen-Überschuss-Rechnung (§ 4 Abs. 3 EStG).

## Was es kann

- **Einstellungen:** Name, Anschrift, Steuernummer, Bankverbindung, Kleinunternehmer ja/nein, Inhaber (Person in hausAkte).
- **Rechnungen:** Entwurf → *stellen*: fortlaufende Nummer je Jahr (`2026-001`, lückenlos über die Tabelle
  `rechnungsnummer`), Rechnungsdatum, PDF (Vorlage `templates/pdf/rechnung.html`), automatisch im Archiv unter
  *Person/Selbstständigkeit/Jahr* abgelegt. Pflichtangaben nach § 14 Abs. 4 UStG werden vor dem Stellen geprüft;
  Kleinunternehmer-Hinweis „Gemäß § 19 UStG wird keine Umsatzsteuer berechnet.“
- **Zahlungseingang:** *Als bezahlt buchen* legt die Einnahme am Zahlungstag an (Zuflussprinzip, § 11 EStG).
- **Storno:** Stornorechnung mit eigener Nummer, die die ursprüngliche vollständig aufhebt; war sie bezahlt, wird die
  Einnahme gegengebucht.
- **Journal:** Ausgaben und sonstige Einnahmen buchen – aus Belegen der Art „Selbstständigkeit“ („Noch zu buchen“, Betrag
  vorgeschlagen) oder ohne Beleg. Übersicht je Kategorie (angelehnt an die Anlage EÜR), Gewinn, CSV-Export.
- **Steuer:** Der Gewinn des Inhabers geht automatisch in die Steuer-Ausfüllhilfe (Feld „Gewinn aus Selbstständigkeit“).

## GoBD

- Buchungen sind in der Datenbank **unveränderbar** (Trigger `buchung_unveraenderbar`): kein Ändern, kein Löschen –
  Korrektur nur per Storno-Buchung mit Verweis (`storno_zu`).
- Positionen gestellter Rechnungen sind unveränderbar (Trigger `position_unveraenderbar`).
- Belege und Rechnungs-PDFs liegen im Archiv (Aufbewahrung der Art „Selbstständigkeit“: 10 Jahre) und in der Sicherung.

## Bewusst nicht enthalten

- **Umsatzsteuer** (Regelbesteuerung, Voranmeldungen, Vorsteuer) – nur Kleinunternehmer.
- **Abschreibung (AfA)** für Anschaffungen über 800 € netto – solche Käufe gesondert behandeln (Steuerberater/ELSTER).
- **E-Rechnung (XRechnung/ZUGFeRD) ausstellen** – Kleinunternehmer sind davon ausgenommen; *empfangen* geht als PDF/XML-Anhang
  über den Mail-Ordner.
- Mahnwesen, Kassenbuch, Bilanz, Gewerbesteuer.
- Eine **Verfahrensdokumentation** (GoBD) ist nicht automatisch erstellt; diese Datei beschreibt das Verfahren in Grundzügen.
