-- Teil A: Ordnerbaum, Einordnung der Dokumente, Dokumentarten als YAML
create table ordner
(
    id         uuid primary key,
    elternteil uuid references ordner on delete cascade,
    name       text not null,
    person_id  uuid references person
);
create unique index ordner_name_je_elternteil on ordner (coalesce(elternteil, '00000000-0000-0000-0000-000000000000'), lower(name));
create unique index ordner_je_person on ordner (person_id) where person_id is not null;

alter table dokument
    add column art      text,
    add column ordner_id uuid references ordner on delete set null,
    add column kann_weg boolean not null default false;
create index dokument_ordner on dokument (ordner_id);

create table dokumentarten
(
    id          int primary key default 1 check (id = 1),
    yaml        text        not null,
    geaendert_am timestamptz not null default now()
);
