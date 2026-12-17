-- Schnitt 5: ausgelesene Gehaltsabrechnungen (ganze Abrechnung als JSON, Monat und Prüfstatus als Spalten)
create table gehaltsabrechnung
(
    dokument_id    uuid primary key references dokument on delete cascade,
    monat          date,
    sicher         boolean     not null,
    daten          jsonb       not null,
    ausgewertet_am timestamptz not null default now()
);

-- schon vorhandene Abrechnungen einmalig auswerten
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'GEHALT', id, 5, 'WARTET', 0, now()
from dokument
where status in ('FERTIG', 'BITTE_BESTAETIGEN', 'KLAERUNG_NOETIG')
  and text ~* '(gehalts|entgelt|verdienst|lohn)\s*-?\s*(und\s+gehalts)?abrechnung'
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
