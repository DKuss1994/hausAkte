#!/usr/bin/env bash
# Test der Datensicherung: Wegwerf-Installation sichern, alles löschen, wiederherstellen, vergleichen.
# Läuft automatisch im Build (SicherungIT) und berührt die echte Installation nicht.
set -euo pipefail
cd "$(dirname "$0")/.."
WURZEL="$(mktemp -d /tmp/hausakte-sicherungstest-XXXX)"
export COMPOSE_PROJECT_NAME="hausakte-sicherungstest-$$"
export COMPOSE_FILE="compose.yaml:deploy/compose.sicherungstest.yaml"
export HAUSAKTE_DATEN="$WURZEL/daten" HAUSAKTE_SICHERUNG_ZIEL="$WURZEL/ziel"
export HAUSAKTE_DB_PASSWORT=test-db-passwort HAUSAKTE_ADMIN_PASSWORT=egal-im-test HAUSAKTE_SICHERUNG_PASSWORT=test-sicherung HAUSAKTE_SCAN_PASSWORT=test-scan
mkdir -p "$HAUSAKTE_DATEN/originals/2026/12" "$HAUSAKTE_SICHERUNG_ZIEL"
aufraeumen() { docker compose down -v > /dev/null 2>&1 || true; rm -rf "$WURZEL"; }
trap aufraeumen EXIT
pruefe() { if eval "$2"; then echo "  ✓ $1"; else echo "  ✗ $1" >&2; exit 1; fi; }

# Skripte ohne .env der echten Installation laufen lassen
cp sichern.sh wiederherstellen.sh "$WURZEL/"
sed -i 's|^cd "$(dirname "$0")"|cd "'"$PWD"'"|; s|^lade_env$|:|' "$WURZEL/sichern.sh" "$WURZEL/wiederherstellen.sh"

echo "== Wegwerf-Installation starten"
docker compose up -d db caddy > /dev/null
# Warten, bis der endgültige Server stabil läuft (beim ersten Start fährt das Image kurz einen vorläufigen Server hoch)
for i in $(seq 1 90); do
    [ "$(docker compose exec -T db psql -U hausakte -d postgres -tAc "select extract(epoch from now() - pg_postmaster_start_time()) > 3" 2>/dev/null)" = "t" ] && break
    sleep 1
done
docker compose exec -T db psql -q -U hausakte -c "create table probe (id int, text text); insert into probe select g, 'Zeile ' || g from generate_series(1, 500) g; create table dokument (id int, erfasst_am timestamptz default now() - interval '1 hour'); insert into dokument (id) select generate_series(1, 3);"
head -c 300000 /dev/urandom > "$HAUSAKTE_DATEN/originals/2026/12/foto.jpg"
echo "Dienstplanauskunft" > "$HAUSAKTE_DATEN/originals/2026/12/text.txt"
docker compose exec -T caddy sh -c 'mkdir -p /data/caddy && echo zertifikat > /data/caddy/probe.crt'
vorher=$(cd "$HAUSAKTE_DATEN" && find originals -type f -exec sha256sum {} + | sort)

echo "== Fehlerfall: kein Passwort"
pruefe "bricht ohne Passwort ab" '! HAUSAKTE_SICHERUNG_PASSWORT= "$WURZEL/sichern.sh" > /dev/null 2>&1'
pruefe "meldet den Fehler in der Statusdatei" 'grep -q "\"erfolg\":false" "$HAUSAKTE_DATEN/sicherung-status.json"'

echo "== Fehlerfall: Ziel nicht erreichbar"
pruefe "bricht bei fehlender Platte ab" '! HAUSAKTE_SICHERUNG_ZIEL=/media/gibt-es-nicht "$WURZEL/sichern.sh" > /dev/null 2>&1'

echo "== Sichern"
"$WURZEL/sichern.sh" > /dev/null
pruefe "Statusdatei meldet Erfolg" 'grep -q "\"erfolg\":true" "$HAUSAKTE_DATEN/sicherung-status.json"'
pruefe "Sicherung ist verschlüsselt (kein Klartext im Ziel)" '! grep -rq "Dienstplanauskunft" "$HAUSAKTE_SICHERUNG_ZIEL"'

echo "== Prüfen und Probe-Wiederherstellung"
"$WURZEL/sichern.sh" --pruefen > /dev/null
pruefe "Prüfung meldet unbeschädigt" 'grep -q "\"erfolg\":true" "$HAUSAKTE_DATEN/sicherung-pruefung.json"'
"$WURZEL/sichern.sh" --probe > /dev/null
pruefe "Probe-Wiederherstellung erfolgreich" 'grep -q "\"erfolg\":true" "$HAUSAKTE_DATEN/sicherung-probe.json"'
pruefe "Probe räumt auf (kein Wegwerf-Container übrig)" '! docker ps -a --format "{{.Names}}" | grep -q "^hausakte-probe-"'

echo "== Alles löschen"
rm -rf "$HAUSAKTE_DATEN/originals"
docker compose exec -T db psql -q -U hausakte -c "drop table probe;"
docker compose exec -T caddy rm -rf /data/caddy

echo "== Wiederherstellen"
"$WURZEL/wiederherstellen.sh" --ja > /dev/null
nachher=$(cd "$HAUSAKTE_DATEN" && find originals -type f -exec sha256sum {} + | sort)
pruefe "alle Dateien mit identischer Prüfsumme" '[ "$vorher" = "$nachher" ]'
pruefe "Datenbank vollständig (500 Zeilen)" '[ "$(docker compose exec -T db psql -U hausakte -tAc "select count(*) from probe")" = "500" ]'
pruefe "Zertifizierungsstelle wiederhergestellt" '[ "$(docker compose exec -T caddy cat /data/caddy/probe.crt)" = "zertifikat" ]'
pruefe "vorherige Dateien als Sicherheitskopie behalten" 'ls -d "$HAUSAKTE_DATEN".vorher-* > /dev/null'
echo "== Fehlerfall: beschädigte Sicherung"
rm -f "$(find "$HAUSAKTE_SICHERUNG_ZIEL/data" -type f | head -1)"
pruefe "Prüfung erkennt fehlende Daten" '! "$WURZEL/sichern.sh" --pruefen > /dev/null 2>&1'
pruefe "und meldet es in der Statusdatei" 'grep -q "\"erfolg\":false" "$HAUSAKTE_DATEN/sicherung-pruefung.json"'
echo "== Sicherungstest bestanden"
