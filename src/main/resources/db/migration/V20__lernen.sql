-- Schnitt 9: Lernbeispiele merken sich Hauptperson und Absender-Kennzeichen (Domain, IBAN, Steuernummer, Telefon)
alter table lernbeispiel add column person_id uuid references person on delete set null;
alter table lernbeispiel add column absender text[]; -- null = noch nicht berechnet (wird beim Lesen aus dem Dokument nachgetragen)

-- Hauptperson vorhandener Beispiele: der Personenordner über dem Ordner des Dokuments
with recursive auf(start, id, elternteil, person_id) as (
    select o.id, o.id, o.elternteil, o.person_id from ordner o
    union all
    select a.start, p.id, p.elternteil, p.person_id from auf a join ordner p on p.id = a.elternteil where a.person_id is null)
update lernbeispiel l
set person_id = a.person_id
from dokument d
         join auf a on a.start = d.ordner_id and a.person_id is not null
where d.id::text = l.quelle;

-- offene Fragen einmal mit dem neuen Wissen prüfen (Stapel-Fragen ausgenommen)
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'ERKENNUNG', k.dokument_id, 5, 'WARTET', 0, now()
from klaerung k
         join dokument d on d.id = k.dokument_id
where k.antwort is null
  and d.art is null
  and not exists (select 1 from jsonb_array_elements(k.vorschlaege) v where v ->> 'art' like '\_\_%')
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
