# ADR-0012: Spring JDBC (JdbcClient) statt JPA
Status: angenommen · 15.12.2026

## Kontext
Der Domänenkern ist reines Java (ADR-0001), Persistenz-Objekte werden ohnehin auf Domänenobjekte abgebildet.
Volltextsuche, Baumabfragen (rekursive CTEs) und die Job-Warteschlange (`SKIP LOCKED`) sind SQL-lastig.

## Entscheidung
Adapter nutzen `JdbcClient` mit explizitem SQL; das Schema gehört allein Flyway. Kein Hibernate.

## Folgen
+ weniger RAM und schnellerer Start, kein verstecktes Lazy-Loading, SQL ist sichtbar und testbar (Testcontainers).
− Mapping-Code von Hand; bewusst in Kauf genommen.
