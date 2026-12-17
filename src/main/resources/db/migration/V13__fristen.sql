-- Schnitt 11a: Fristen, Zahlungsziele, Kündigungs- und andere Termine
create table frist
(
    id           uuid primary key,
    dokument_id  uuid    not null references dokument on delete cascade,
    datum        date    not null,
    uhrzeit      time,
    art          text    not null,
    beschreibung text    not null,
    unsicher     boolean not null default false,
    erledigt     boolean not null default false,
    manuell      boolean not null default false
);
create index frist_offen on frist (datum) where not erledigt;

-- vorhandene Dokumente einmalig nach Fristen durchsuchen
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'FRISTEN', id, 5, 'WARTET', 0, now()
from dokument where text is not null
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
