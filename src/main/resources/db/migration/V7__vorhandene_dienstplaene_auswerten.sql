-- Dienstpläne, die vor Schnitt 4 verarbeitet wurden, einmalig zur Auswertung einreihen
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'DIENSTPLAN', id, 10, 'WARTET', 0, now()
from dokument
where status = 'FERTIG' and text ~* 'dienst\s*plan\s*auskun'
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
