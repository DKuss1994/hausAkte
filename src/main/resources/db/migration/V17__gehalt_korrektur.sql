-- Schnitt 5b: von Hand berichtigte Werte einer Gehaltsabrechnung (bleiben beim Neu-Auswerten erhalten)
alter table gehaltsabrechnung add column korrektur jsonb;
