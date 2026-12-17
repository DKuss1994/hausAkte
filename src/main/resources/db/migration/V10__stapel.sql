-- Etappe 3: Fotos, die zusammen hochgeladen wurden, bilden einen Stapel (Reihenfolge = Aufnahmezeit)
alter table dokument
    add column stapel_id  uuid,
    add column stapel_pos int not null default 0;
create index dokument_stapel on dokument (stapel_id) where stapel_id is not null;
