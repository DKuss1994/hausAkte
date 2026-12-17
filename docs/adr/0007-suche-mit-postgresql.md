# ADR-0007: Volltextsuche mit PostgreSQL (german + pg_trgm + unaccent)
Status: vorgeschlagen · 15.12.2026

## Entscheidung
`tsvector` mit Konfiguration `german` (Stammformen: „Abrechnungen“ → „abrechn“), gewichtet nach Titel/Feldern/OCR-Text,
`ts_headline` für Treffer-Ausschnitte, `pg_trgm` für Tippfehler-Toleranz. Kein Elasticsearch/OpenSearch
(zu viel RAM für diese Maschine, für einige tausend Dokumente unnötig).
