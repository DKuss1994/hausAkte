-- Einfache Einstellungen der App (Schlüssel → Wert), z. B. ob Mails automatisch abgeholt werden.
create table einstellung (
    schluessel   text primary key,
    wert         text not null,
    geaendert_am timestamptz not null default now()
);
