-- Schnitt 4: ausgewertete Dienstpläne (ganzer Plan als JSON, Zeitraum und Status für Listen)
create table dienstplan
(
    dokument_id    uuid primary key references dokument on delete cascade,
    von            date,
    bis            date,
    sicher         boolean     not null,
    daten          jsonb       not null,
    ausgewertet_am timestamptz not null default now()
);
create index dienstplan_zeitraum on dienstplan (von desc);
