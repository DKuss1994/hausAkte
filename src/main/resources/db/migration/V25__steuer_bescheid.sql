-- Gelesene Einkommensteuerbescheide (für die Bescheidprüfung)
create table steuer_bescheid (
    dokument_id     uuid primary key references dokument(id) on delete cascade,
    jahr            integer not null,
    datum           date,
    einkommensteuer bigint,
    soli            bigint,
    erstattung      bigint,
    zve             bigint,
    vorlaeufig      boolean not null default false,
    hinweise        jsonb not null default '[]',
    gelesen_am      timestamptz not null default now()
);

-- Vorhandene Finanzamt-Dokumente noch einmal prüfen lassen (jetzt auch auf Bescheide)
delete from steuer_pruefung where dokument_id in (select id from dokument where art = 'finanzamt');
