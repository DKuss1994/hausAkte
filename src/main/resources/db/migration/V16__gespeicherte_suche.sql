-- Schnitt 7b: gespeicherte Suchen
create table gespeicherte_suche
(
    id          uuid primary key,
    name        text        not null unique,
    abfrage     text        not null, -- Query-String der Suchseite, z. B. q=Strom&art=rechnung
    erstellt_am timestamptz not null default now()
);
