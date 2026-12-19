-- Buchhaltung für eine (nebenberufliche) Selbstständigkeit: Kunden, Rechnungen, EÜR-Journal.
-- GoBD: Buchungen sind unveränderbar (Korrektur nur per Storno-Buchung); gestellte Rechnungen ebenso.

create table kunde (
    id          uuid primary key,
    name        text not null,
    anschrift   text not null default '',
    email       text,
    erstellt_am timestamptz not null default now()
);

create table rechnung (
    id                uuid primary key,
    nummer            text unique,                       -- erst beim Stellen vergeben, fortlaufend je Jahr
    kunde_id          uuid not null references kunde(id),
    rechnungsdatum    date,
    leistungszeitraum text not null default '',
    status            text not null check (status in ('ENTWURF', 'GESTELLT', 'BEZAHLT', 'STORNIERT')),
    bezahlt_am        date,
    storno_zu         uuid references rechnung(id),       -- diese Rechnung storniert jene
    dokument_id       uuid references dokument(id) on delete set null,
    erstellt_am       timestamptz not null default now()
);

create table rechnung_position (
    rechnung_id      uuid not null references rechnung(id) on delete cascade,
    nr               integer not null,
    beschreibung     text not null,
    menge            numeric(12, 2) not null,
    einheit          text not null default '',
    einzelpreis_cent bigint not null,
    primary key (rechnung_id, nr)
);

create table rechnungsnummer (
    jahr    integer primary key,
    letzte  integer not null
);

create table buchung (
    id              uuid primary key,
    datum           date not null,
    art             text not null check (art in ('EINNAHME', 'AUSGABE')),
    kategorie       text not null,
    cent            bigint not null,
    beschreibung    text not null,
    beleg_id        uuid references dokument(id) on delete set null,
    rechnung_id     uuid references rechnung(id),
    storno_zu       uuid references buchung(id),
    person_id       uuid references person(id),
    erstellt_am     timestamptz not null default now(),
    erstellt_von    text not null
);
create index buchung_datum on buchung (datum);

-- Unveränderbarkeit (GoBD): Buchungen nie ändern oder löschen; Positionen gestellter Rechnungen nie ändern.
create function buchung_unveraenderbar() returns trigger language plpgsql as $$
begin
    -- Ausnahme: Beleg-Verweis darf beim Löschen des Dokuments auf NULL gehen (ON DELETE SET NULL)
    if tg_op = 'UPDATE' and new.beleg_id is null and old.beleg_id is not null
       and (new.datum, new.art, new.kategorie, new.cent, new.beschreibung) is not distinct from
           (old.datum, old.art, old.kategorie, old.cent, old.beschreibung) then
        return new;
    end if;
    raise exception 'Buchungen sind unveränderbar (GoBD) – bitte stornieren.';
end $$;
create trigger buchung_unveraenderbar before update or delete on buchung
    for each row execute function buchung_unveraenderbar();

create function position_unveraenderbar() returns trigger language plpgsql as $$
declare st text;
begin
    select status into st from rechnung where id = coalesce(new.rechnung_id, old.rechnung_id);
    if st is not null and st <> 'ENTWURF' then
        raise exception 'Positionen einer gestellten Rechnung sind unveränderbar.';
    end if;
    return coalesce(new, old);
end $$;
create trigger position_unveraenderbar before insert or update or delete on rechnung_position
    for each row execute function position_unveraenderbar();
