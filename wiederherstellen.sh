#!/usr/bin/env bash
# Stellt hausAkte aus einer Sicherung wieder her (Datenbank, Dateien, Zertifizierungsstelle).
#   ./wiederherstellen.sh [sicherungsstand]     Standard: neuester Stand; fragt vorher nach
#   ./wiederherstellen.sh --ja [stand]          ohne Rückfrage
# Die bisherigen Dateien bleiben als <daten>.vorher-<zeit> erhalten.
set -euo pipefail
cd "$(dirname "$0")"
# .env als reinen Text einlesen (nicht ausführen); bereits gesetzte Umgebungsvariablen haben Vorrang
lade_env() {
    [ -f .env ] || return 0
    local zeile schluessel wert
    while IFS= read -r zeile || [ -n "$zeile" ]; do
        [[ "$zeile" =~ ^[A-Za-z_][A-Za-z0-9_]*= ]] || continue
        schluessel="${zeile%%=*}"; wert="${zeile#*=}"; wert="${wert%\"}"; wert="${wert#\"}"
        [ -n "${!schluessel+x}" ] || export "$schluessel=$wert"
    done < .env
}
lade_env

JA=false; [ "${1:-}" = "--ja" ] && { JA=true; shift; }
STAND="${1:-latest}"
DATEN="$(realpath -m "${HAUSAKTE_DATEN:-./daten}")"
ZIEL="${HAUSAKTE_SICHERUNG_ZIEL:-$HOME/hausakte-sicherung}"
[ -n "${HAUSAKTE_SICHERUNG_PASSWORT:-}" ] || { echo "FEHLER: HAUSAKTE_SICHERUNG_PASSWORT fehlt (.env)." >&2; exit 1; }
[ -f "$ZIEL/config" ] || { echo "FEHLER: Keine Sicherung in $ZIEL gefunden." >&2; exit 1; }

if ! $JA; then
    read -r -p "hausAkte aus Sicherung '$STAND' wiederherstellen? Die App wird dafür kurz gestoppt. [ja/nein] " antwort
    [ "$antwort" = "ja" ] || { echo "Abgebrochen."; exit 1; }
fi

TEMP="$(mktemp -d "${DATEN%/*}/.wiederherstellung-XXXX")"
trap 'rm -rf "$TEMP"' EXIT
echo "== Sicherung entpacken"
docker run --rm --user "$(id -u):$(id -g)" -e RESTIC_PASSWORD="$HAUSAKTE_SICHERUNG_PASSWORT" -e RESTIC_CACHE_DIR=/tmp \
    -v "$ZIEL:/repo:ro" -v "$TEMP:/ziel" restic/restic:0.20.0 -r /repo restore "$STAND" --no-lock --target /ziel > /dev/null

echo "== App anhalten"
docker compose stop app > /dev/null 2>&1 || true
docker compose up -d db caddy > /dev/null
# Warten, bis der endgültige Server stabil läuft (beim ersten Start fährt das Image kurz einen vorläufigen Server hoch)
for i in $(seq 1 60); do
    [ "$(docker compose exec -T db psql -U hausakte -d postgres -tAc "select extract(epoch from now() - pg_postmaster_start_time()) > 3" 2>/dev/null)" = "t" ] && break
    sleep 1
done

echo "== Dateien zurückspielen"
if [ -d "$DATEN" ]; then mv "$DATEN" "$DATEN.vorher-$(date +%Y%m%d-%H%M%S)"; fi
mv "$TEMP/daten" "$DATEN"

echo "== Datenbank zurückspielen"
docker compose exec -T db psql -q -U hausakte -d postgres \
    -c "drop database if exists hausakte with (force)" -c "create database hausakte owner hausakte" > /dev/null
docker compose exec -T db pg_restore -U hausakte -d hausakte --no-owner < "$DATEN/.sicherung/datenbank.dump"

if [ -f "$DATEN/.sicherung/caddy.tar" ]; then
    echo "== Zertifizierungsstelle zurückspielen"
    docker compose exec -T caddy sh -c 'rm -rf /data/* && tar -C /data -xf -' < "$DATEN/.sicherung/caddy.tar"
    docker compose restart caddy > /dev/null
fi

echo "== App starten"
docker compose up -d > /dev/null
echo "== Fertig. Frühere Dateien liegen unter $DATEN.vorher-* und können gelöscht werden, wenn alles passt."
