-- Schnitt 1: Personen, Benutzer, Dokumente mit Originalen

create table person
(
    id          uuid primary key,
    name        text        not null,
    art         text        not null check (art in ('MENSCH', 'HAUSHALT')),
    erstellt_am timestamptz not null default now()
);
create unique index person_name_eindeutig on person (lower(name));

create table benutzer
(
    id            uuid primary key,
    login         text        not null unique,
    passwort_hash text        not null,
    rolle         text        not null check (rolle in ('ADMIN', 'MITGLIED')),
    person_id     uuid references person,
    erstellt_am   timestamptz not null default now()
);

create table dokument
(
    id          uuid primary key,
    titel       text        not null,
    status      text        not null,
    erfasst_am  timestamptz not null,
    erfasst_von text        not null
);
create index dokument_erfasst_am on dokument (erfasst_am desc);

create table dokument_person
(
    dokument_id uuid not null references dokument on delete cascade,
    person_id   uuid not null references person,
    primary key (dokument_id, person_id)
);

create table original
(
    dokument_id uuid    not null references dokument on delete cascade,
    nr          int     not null,
    dateiname   text    not null,
    format      text    not null,
    groesse     bigint  not null,
    sha256      char(64) not null,
    pfad        text    not null unique,
    primary key (dokument_id, nr)
);
create index original_sha256 on original (sha256);
