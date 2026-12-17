-- Schnitt 2: Verarbeitungsergebnis am Dokument, Seiten mit OCR-Ergebnis, Job-Warteschlange

alter table dokument
    add column text          text,
    add column pdf_pfad      text,
    add column vorschau_pfad text,
    add column warnungen     text[] not null default '{}',
    add column konfidenz     numeric(5, 2),
    add column fehlergrund   text;

create table seite
(
    dokument_id    uuid    not null references dokument on delete cascade,
    nr             int     not null,
    bild_pfad      text    not null,
    warnungen      text[]  not null default '{}',
    ecken_gefunden boolean not null,
    drehung        int     not null,
    variante       text    not null,
    psm            int     not null,
    konfidenz      numeric(5, 2) not null,
    text           text    not null,
    woerter        jsonb   not null,
    primary key (dokument_id, nr)
);

create table job
(
    id          uuid primary key,
    schritt     text        not null,
    dokument_id uuid        not null,
    prioritaet  int         not null,
    status      text        not null check (status in ('WARTET', 'LAEUFT', 'ERLEDIGT', 'FEHLGESCHLAGEN')),
    versuche    int         not null default 0,
    nicht_vor   timestamptz not null,
    fehler      text,
    erstellt_am timestamptz not null default now()
);
-- höchstens ein offener Job je Schritt und Dokument
create unique index job_offen_eindeutig on job (schritt, dokument_id) where status in ('WARTET', 'LAEUFT');
create index job_faellig on job (status, prioritaet desc, nicht_vor) where status = 'WARTET';
