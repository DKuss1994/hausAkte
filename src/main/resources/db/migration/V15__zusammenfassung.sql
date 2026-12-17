-- Schnitt 10: Zusammenfassungen langer Schreiben (lokales Sprachmodell)
create table zusammenfassung
(
    dokument_id uuid primary key references dokument on delete cascade,
    kurz        text        not null,
    punkte      text        not null default '', -- eine Zeile je Punkt
    erstellt_am timestamptz not null default now()
);

insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'ZUSAMMENFASSUNG', id, 5, 'WARTET', 0, now()
from dokument where length(text) >= 800 and not kann_weg
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
