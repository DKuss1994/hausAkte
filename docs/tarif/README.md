# Tarifgrundlagen für den Abgleich Dienstplan ↔ Abrechnung

Öffentliche Quellen (nicht mitgeliefert, bitte selbst herunterladen, z. B. von [bdsw.de](https://www.bdsw.de)):

| Datei | Inhalt |
|---|---|
| `NRW-MTV-AVE-2025.pdf` | Manteltarifvertrag Sicherheitsdienstleistungen NRW (16.01.2017, Protokollnotizen 03.05.2024), allgemeinverbindlich ab 22.01.2025 |
| `NRW-LTV-AVE-2025.pdf` | Lohntarifvertrag NRW (gültig ab 01.04.2025, kündbar zum 31.12.2026), allgemeinverbindlich, **ohne** Lohngruppen 8a–8c, 9, 10, 11c–11eb, 12, 13 |

## Zuschläge laut MTV NRW § 3

| Nr. | Zuschlag | Satz | Basis |
|---|---|---|---|
| 1 | Mehrarbeit ab der 241. Monatsstunde | 25 % | Stunden-Grundlohn der Lohngruppe |
| 2 | Arbeit an Freischichttagen (entfällt bei Nachgewährung binnen 6 Wochen) | 50 % | 〃 |
| 3 | Sonntag 00–24 Uhr | 50 % | 〃 |
| 4 | Gesetzlicher Feiertag, auch auf Sonntag; Oster- und Pfingstsonntag; 24.12. und 31.12. **ab 14 Uhr** | **100 %** | 〃 |
| 5 | Nacht 22–6 Uhr (Nachtarbeitnehmer nach § 2 Abs. 5 ArbZG) | 10 % | jeweiliger Stundengrundlohn |
| 6 | Treffen mehrere zusammen, gilt **nur der höchste** – außer Mehrarbeit (1) und Nacht (5), die kommen dazu | | |

Beispiel: Sonntag + Feiertag = 100 % (nicht 150 %). Sonntagsnacht = 50 % + 10 %.

## Stundensätze

Die Sätze stehen als Beispiel in `src/main/java/de/hausakte/gehalt/domain/Tarif.java` (`NRW_SICHERHEIT`):
ein normaler Satz (Lohngruppe 7 laut LTV) und ein höherer Satz „T1“ für bestimmte Dienste. Welche Lohngruppe gilt,
hängt von Tätigkeit und Einsatzort ab. Die Sätze müssen an den eigenen Arbeitsvertrag angepasst werden.
Die Lohngruppe gilt jeweils für die **ganze Schicht** nach der überwiegenden Tätigkeit (LTV 2.5).

## Annahmen der App

- Es gilt der Tarif (Feiertag 100 %).
- Der T1-Satz gilt genau für Dienste „Tagschicht 1…“ und „Nachtschicht 1…“.
- Zuschläge werden **im selben Monat** abgerechnet (nicht im Folgemonat).
- Pausen liegen nicht im Nachtfenster 22–6 Uhr.

```yaml
tarif: nrw-sicherheit
saetze:                      # gültig_ab → Satz; Zuordnung über den Dienstnamen
  t1:     { dienste: ["Tagschicht 1*", "Nachtschicht 1*"], ab: { 2025-04-01: 18.85, 2026-02-01: 19.54, 2026-05-01: 19.51 } }
  normal: { dienste: ["*"],                                ab: { 2025-04-01: 17.30, 2026-02-01: 17.91 } }
zuschlaege:
  nacht:    { prozent: 10,  von: "22:00", bis: "06:00", kombinierbar: true }
  sonntag:  { prozent: 50 }
  feiertag: { prozent: 100, zusatz: [ostersonntag, pfingstsonntag, "24.12. ab 14:00", "31.12. ab 14:00"] }
  mehrarbeit: { prozent: 25, ab_monatsstunde: 241, kombinierbar: true }
  regel: hoechster_zuschlag_zaehlt
feiertage: NW               # lokal berechnet (Ostern nach Gauß), keine Online-Abfrage
```

Hinweis: Das ist eine Rechenhilfe zum Nachfragen beim Arbeitgeber, keine Rechtsberatung. Betriebs- oder
Arbeitsvertragsregeln können abweichen.
