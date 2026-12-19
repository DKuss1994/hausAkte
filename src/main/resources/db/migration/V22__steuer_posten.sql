-- Steuerlich relevante Beträge aus Belegen (automatisch gelesen, von Hand bestätigt/geändert/verworfen).
create table steuer_posten (
    id           uuid primary key,
    dokument_id  uuid not null references dokument(id) on delete cascade,
    jahr         integer not null,
    kategorie    text not null,
    cent         bigint not null,
    person_id    uuid references person(id),
    beschreibung text,
    quelle       text not null,
    status       text not null check (status in ('VORSCHLAG', 'BESTAETIGT', 'VERWORFEN')),
    erstellt_am  timestamptz not null default now()
);
create index steuer_posten_jahr on steuer_posten (jahr);
create index steuer_posten_dokument on steuer_posten (dokument_id);

-- Welche Dokumente mit welcher Art schon auf Steuerposten geprüft wurden.
create table steuer_pruefung (
    dokument_id uuid primary key references dokument(id) on delete cascade,
    art         text,
    geprueft_am timestamptz not null default now()
);
