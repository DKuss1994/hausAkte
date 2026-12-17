-- Schnitt 7: Volltextsuche (deutsche Wortstämme), Tippfehlertoleranz (Trigramme), Dokumentdatum für Zeitraumfilter
alter table dokument add column datum date;
alter table dokument add column suchvektor tsvector generated always as (
    setweight(to_tsvector('german', coalesce(titel, '')), 'A') ||
    setweight(to_tsvector('german', coalesce(text, '')), 'C')) stored;
create index dokument_suchvektor on dokument using gin (suchvektor);
create index dokument_text_trgm on dokument using gin (text gin_trgm_ops);
create index dokument_titel_trgm on dokument using gin (titel gin_trgm_ops);
create index dokument_datum on dokument (datum);
