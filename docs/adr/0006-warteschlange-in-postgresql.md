# ADR-0006: Job-Warteschlange in PostgreSQL
Status: vorgeschlagen · 15.12.2026

## Entscheidung
Eigene Tabelle `job` mit Priorität, Versuchen, `nicht_vor` und `SELECT … FOR UPDATE SKIP LOCKED`; ein Worker-Thread
(konfigurierbar), optionales Nachtfenster. Kein JobRunr/Quartz, kein Message-Broker.

## Begründung
Ein Nutzer-Haushalt, wenige hundert Jobs am Tag: Postgres reicht und spart RAM. Status, Neustart und
„LLM-Schritte nachholen“ sind direkt per SQL sichtbar und testbar (Testcontainers).
