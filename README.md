# hausAkte

Die Dokumentenablage für die Familie: Papier fotografieren, scannen oder hochladen. hausAkte liest den Text, erkennt,
was es ist und wem es gehört, sortiert es in Ordner ein und macht alles durchsuchbar. Es läuft **komplett lokal** auf
einem eigenen Rechner im Heimnetz, ohne Cloud, ohne Telemetrie und ohne externe Dienste.

## Was hausAkte kann

- **Erfassen:** Fotos direkt vom Handy (installierbare Web-App), Upload im Browser, Netzwerkscanner
  über eine Windows-Freigabe oder Anhänge aus einem eigenen **Mail-Ordner** (IMAP, auf Knopfdruck oder automatisch).
  Mehrere Fotos eines Briefs werden zu einem mehrseitigen Dokument zusammengeführt.
- **Formate:** JPG, PNG, HEIC, PDF, ZIP sowie **Excel, Word und CSV** (über LibreOffice; der Text kommt direkt aus der
  Datei, ohne Texterkennung).
- **Lesen:** Bildaufbereitung und Texterkennung mit Tesseract/OCRmyPDF. Das Ergebnis ist ein durchsuchbares PDF.
- **Erkennen und einsortieren:** Dokumentart und Person werden in drei Stufen bestimmt:
  1. Regeln mit Stichwörtern,
  2. Lernen aus bestätigten Dokumenten (bekannte Absender, ähnliche Briefe),
  3. optional ein lokales Sprachmodell über Ollama.

  Ist sich hausAkte sicher, sortiert es selbst ein. Sonst fragt es in der **Klärungs-Inbox** nach oder bittet um ein
  kurzes **OK**. Aus jeder Antwort lernt es.
- **Finden:** Volltextsuche (PostgreSQL, Deutsch), Filter, gespeicherte Suchen und eine Baum-Übersicht als CSV oder Markdown.
- **Fristen** werden aus dem Text erkannt, mit Kalender-Abo (.ics).
- **Steuer-Mappe** pro Jahr (auch als ZIP), **Aufbewahrungsfristen** mit Hinweis, was weg darf, und **Dubletten-Erkennung**.
- **Kurzfassungen** längerer Briefe über das lokale Sprachmodell.
- **Dienstpläne** (Format „Dienstplanauskunft“) werden als Tabelle gelesen, geprüft und als CSV oder Kalender (.ics) exportiert.
- **Gehaltsabrechnungen** werden ausgelesen und nachgerechnet. Der Abgleich mit dem Dienstplan richtet sich nach dem
  Tarif Sicherheitsdienstleistungen NRW (siehe [docs/tarif](docs/tarif/README.md)). Für andere Tarife muss man
  `Tarif` anpassen.
- **Steuer:** Ausfüllhilfe und Schätzung der Einkommensteuer (ab 2026) mit Zusammen-/Einzelveranlagung, Werten aus
  Lohnsteuerbescheinigungen und Dienstplänen sowie steuerlich relevanten Beträgen, die hausAkte im Hintergrund aus
  Belegen sammelt (Kita, Handwerker, Nebenkosten, Krankheitskosten, Spenden). Regeln mit Quellen in
  [docs/steuer](docs/steuer/README.md). Keine Steuerberatung – verbindlich ist der Bescheid.
- **Buchhaltung** für eine nebenberufliche Selbstständigkeit (Kleinunternehmer): Rechnungen schreiben (PDF,
  fortlaufende Nummern, Storno), EÜR-Journal mit unveränderbaren Buchungen (GoBD), Gewinn fließt in die Steuer.
  Siehe [docs/buchhaltung.md](docs/buchhaltung.md).
- **Datensicherung:** verschlüsselt mit restic, nächtlich per cron. Die Startseite zeigt, ob die letzte Sicherung
  geklappt hat.

Die Oberfläche und der Code sind deutsch.

## Voraussetzungen

- Linux-Rechner (getestet mit Ubuntu) mit **Docker + Compose** und **Java 21**
- 8 GB RAM reichen. Mehr hilft dem Sprachmodell.
- Optional: [Ollama](https://ollama.com) nativ auf dem Rechner mit `qwen2.5:7b-instruct`. Ohne Ollama funktionieren
  Erkennung und Lernen trotzdem, es fehlen nur die dritte Stufe und die Kurzfassungen.

## Installation

```bash
cp .env.example .env          # Werte eintragen, Passwörter z. B. mit: openssl rand -hex 24
chmod 600 .env
./bauen.sh                    # Werkzeug-Image (OCR), JAR mit allen Tests, Container starten
```

`./bauen.sh` ist auch der Weg für jedes Update. Beim ersten Mal lädt Docker die OCR-Werkzeuge und LibreOffice (~1,5 GB).

Danach ist hausAkte unter `https://<HAUSAKTE_HOST>` erreichbar, z. B. https://hausakte.fritz.box. Angemeldet wird
mit `HAUSAKTE_ADMIN_LOGIN` und `HAUSAKTE_ADMIN_PASSWORT` aus der `.env`.

## Benutzer und Personen

- Beim **allerersten Start** legt hausAkte das Admin-Konto, die Person `HAUSAKTE_ADMIN_NAME`, die Personen aus
  `HAUSAKTE_PERSONEN` (kommagetrennt) und „Haushalt“ an.
- **Weitere Konten** legt ein Admin unter **Benutzer** an. Alle Benutzer sehen alle Dokumente, nur Admins verwalten
  Benutzer ([ADR-0013](docs/adr/0013-sichtbarkeit-alle-sehen-alles.md)).
- **Dokumentarten** (Stichwörter, Zielordner, Aufbewahrung) lassen sich unter **Arten** in der Oberfläche anpassen.
  Die Vorgabe steht in `src/main/resources/profile/dokumentarten.yaml`.

## Handy einrichten (einmalig)

Kamera und App-Installation funktionieren am Handy nur über HTTPS. hausAkte bringt dafür eine eigene, lokale
Zertifizierungsstelle mit (Caddy `tls internal`), der das Handy einmal vertrauen muss.

1. Im Heimnetz im Browser `http://<HAUSAKTE_HOST>/zertifikat` öffnen. Die Datei `hausakte-ca.crt` wird heruntergeladen.
2. Android: **Einstellungen → Sicherheit → Verschlüsselung & Anmeldedaten → Zertifikat installieren → CA-Zertifikat**
   und die Datei auswählen. Die Menünamen weichen je nach Hersteller ab, die Suche nach „Zertifikat“ hilft.
3. `https://<HAUSAKTE_HOST>` in Chrome öffnen, anmelden, Menü → **Zum Startbildschirm hinzufügen**.

## Scannen mit einem Netzwerkdrucker

- hausAkte stellt die Windows-Freigabe `\\<rechner>\scans` bereit (Benutzer `scanner`, Passwort
  `HAUSAKTE_SCAN_PASSWORT`). Sie zeigt auf `daten/inbox`.
- Alles, was dort landet, wird nach etwa 30 Sekunden abgeholt und wie ein Upload verarbeitet.
- Am Drucker ein Profil „Scannen an Netzwerk“ mit diesem Pfad, Benutzer und Passwort anlegen, Dateityp „PDF mehrseitig“.
- Kann der Drucker nur das alte Freigabe-Protokoll: `HAUSAKTE_SCAN_MIN_PROTOKOLL=NT1` in die `.env`.

## Dokumente per Mail

- Im Postfach einen eigenen Ordner anlegen (Standard: `hausAkte`) und IMAP erlauben, am besten mit einem
  anwendungsspezifischen Passwort.
- In der `.env`: `HAUSAKTE_MAIL_AKTIV=true`, `HAUSAKTE_MAIL_HOST`, `HAUSAKTE_MAIL_BENUTZER`, `HAUSAKTE_MAIL_PASSWORT`.
- hausAkte liest **nur diesen Ordner**. PDF-, Bild-, Excel- und Word-Anhänge werden übernommen, die Mail wandert nach
  `hausAkte/importiert` (ohne brauchbaren Anhang: `hausAkte/nicht übernommen`).
- Abgeholt wird auf Knopfdruck unter **Hochladen**; dort lässt sich auch „automatisch alle 5 Minuten“ einschalten.

## Datensicherung

- `./sichern.sh` sichert Datenbank, alle Dateien, die lokale Zertifizierungsstelle und die `.env` **verschlüsselt**
  mit restic nach `HAUSAKTE_SICHERUNG_ZIEL`. Behalten werden 7 tägliche, 4 wöchentliche und 12 monatliche Stände.
- `./sichern.sh --zeitplan` richtet die nächtliche Sicherung um 03:00 ein.
- `./sichern.sh --pruefen` prüft die Sicherung auf Beschädigung (sonntags automatisch), `./sichern.sh --probe` spielt den
  neuesten Stand probeweise in eine Wegwerf-Datenbank ein (monatlich automatisch). Ergebnisse stehen auf der Startseite.
- `./sichern.sh --liste` zeigt alle Stände, `./wiederherstellen.sh [stand]` spielt einen Stand zurück.
- `sudo deploy/zweite-platte-einrichten.sh /dev/sdX1 <benutzer>` richtet eine zweite Platte als Sicherungsziel ein.
  **Achtung: Die Partition wird dabei formatiert.**

**Wichtig:** `HAUSAKTE_SICHERUNG_PASSWORT` zusätzlich auf Papier aufbewahren. Ohne dieses Passwort lässt sich keine
Sicherung öffnen.

## Entwicklung und Tests

```bash
./mvnw verify     # Unit-Tests, Architekturregeln (Spring Modulith), Integrationstests (Testcontainers), Abdeckung
```

Die Tests brauchen Docker und das Werkzeug-Image `hausakte-werkzeuge`. Einmal `./bauen.sh` ausführen oder
`docker build -t hausakte-werkzeuge deploy/werkzeuge`. Der Build schlägt fehl, wenn ein Test rot ist, eine
Architekturregel verletzt wird oder der Domänenkern unter 90 % Zeilenabdeckung fällt.

**Golden-File-Tests** mit eigenen echten Dokumenten (`./mvnw verify -Pgolden`) erwarten ihre Daten in
`testdata/private/`. Der Ordner steht in `.gitignore` und darf nie hochgeladen werden. Ohne die Daten werden diese
Tests übersprungen.

Architektur: [docs/architecture.md](docs/architecture.md) · Entscheidungen: [docs/adr/](docs/adr/)

### Vor dem Veröffentlichen eines eigenen Forks

Wer mit eigenen Dokumenten testet, sollte vor jedem Push prüfen, dass keine echten Namen oder Nummern im Code stehen:

```bash
deploy/vor-veroeffentlichung-pruefen.sh ~/meine-verbotenen-woerter.txt
```

Die Wortliste (ein Begriff pro Zeile: Namen, Adresse, IBAN …) liegt **außerhalb** des Repositorys.

## Lizenz

[GNU Affero General Public License v3.0](LICENSE). Wer hausAkte verändert und anderen als Dienst anbietet, muss den
geänderten Quelltext ebenfalls offenlegen.

Die Gehaltsprüfung ist eine Rechenhilfe zum Nachfragen beim Arbeitgeber, keine Rechts- oder Steuerberatung.
