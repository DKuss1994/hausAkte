-- Verbesserter Abrechnungsleser: alle vorhandenen Abrechnungen einmal neu auslesen (Korrekturen bleiben erhalten)
insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
select gen_random_uuid(), 'GEHALT', dokument_id, 10, 'WARTET', 0, now()
from gehaltsabrechnung
on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing;
