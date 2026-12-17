# ADR-0008: Verschlüsselung „einfach, aber wirksam“, Backups mit restic
Status: vorgeschlagen (überarbeitet 15.12.2026 nach Rückmeldung: soll einfach zu nutzen sein)

## Kontext
Die Daten sind privat, aber keine Hochsicherheitsdaten. Niemand soll beim Hochfahren ein Passwort eintippen müssen.
Die Systemplatte ist nicht verschlüsselt, ein TPM ist im Moment nicht aktiv (`/dev/tpm0` fehlt; der i5-7600K
unterstützt Intel PTT, das man meist im BIOS einschalten kann).

## Entscheidung
1. **Backups immer verschlüsselt** (restic, AES-256). Das Passwort liegt in einer Datei außerhalb des Repos
   und zusätzlich ausgedruckt im Familienordner. Backups sind die Kopien, die am ehesten „wandern“ (externe Platte, NAS).
2. **Daten auf dem Rechner** (`/data` + Postgres) in einem LUKS-Container, der beim Start **automatisch** entsperrt wird:
   - bevorzugt über das TPM (PTT im BIOS einschalten, `systemd-cryptenroll --tpm2-device=auto`), sonst
   - über eine Schlüsseldatei auf einem USB-Stick.
   Bedienung: nichts. Schutz: Platte oder Backup allein ist ohne Schlüssel unlesbar.
3. Keine Verschlüsselung einzelner Felder in der App (würde die Volltextsuche verhindern).

Umsetzung erst in Schnitt 12; bis dahin liegen Daten in einem normalen Docker-Volume.
