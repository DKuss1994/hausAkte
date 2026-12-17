-- Schnitt 11c: inhaltliche Dubletten
create table dublette
(
    id           uuid primary key,
    dokument_a   uuid    not null references dokument on delete cascade,
    dokument_b   uuid    not null references dokument on delete cascade,
    aehnlichkeit numeric(4, 3) not null,
    keine        boolean not null default false,
    check (dokument_a < dokument_b),
    unique (dokument_a, dokument_b)
);
create index dublette_offen on dublette (dokument_a, dokument_b) where not keine;

insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'DUBLETTEN', id, 5, 'WARTET', 0, now()
from dokument where text is not null
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
