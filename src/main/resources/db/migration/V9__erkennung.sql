-- Teil B: Klärungs-Inbox und was die Erkennung lernt
create table klaerung
(
    id          uuid primary key,
    dokument_id uuid        not null references dokument on delete cascade,
    frage       text        not null,
    vorschlaege jsonb       not null,
    gruende     jsonb       not null,
    antwort     jsonb,
    erstellt    timestamptz not null
);
create index klaerung_offen on klaerung (erstellt) where antwort is null;

create table person_nummer
(
    person_id uuid not null references person on delete cascade,
    nummer    text not null unique,
    primary key (person_id, nummer)
);

create table lernbeispiel
(
    quelle text primary key,
    art    text not null,
    text   text not null,
    erstellt timestamptz not null default now()
);

-- schon verarbeitete, noch nicht einsortierte Dokumente einmalig erkennen lassen
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'ERKENNUNG', id, 5, 'WARTET', 0, now()
from dokument
where status = 'FERTIG' and art is null and not kann_weg
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
