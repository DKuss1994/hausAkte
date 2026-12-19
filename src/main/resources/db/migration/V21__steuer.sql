-- Von Hand erfasste oder korrigierte Angaben für die Steuer-Ausfüllhilfe, je Steuerjahr.
create table steuer_angaben (
    jahr         integer primary key,
    daten        jsonb not null,
    geaendert_am timestamptz not null default now()
);
