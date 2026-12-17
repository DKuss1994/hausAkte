-- Dokumente, die vor Einführung der Warteschlange hochgeladen wurden, nachträglich zur Verarbeitung einreihen
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'OCR', id, 10, 'WARTET', 0, now()
from dokument
where status = 'WARTET'
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
