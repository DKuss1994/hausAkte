#!/usr/bin/env bash
# Datensicherung von hausAkte: Datenbank + Dateien + lokale Zertifizierungsstelle + .env, verschlüsselt mit restic.
#   ./sichern.sh              Sicherung jetzt ausführen
#   ./sichern.sh --zeitplan   nächtliche Sicherung (03:00) per crontab einrichten
#   ./sichern.sh --liste      vorhandene Sicherungsstände anzeigen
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

PROJEKT="${COMPOSE_PROJECT_NAME:-hausakte}"
DATEN="$(realpath -m "${HAUSAKTE_DATEN:-./daten}")"
STANDARD_ZIEL="$HOME/hausakte-sicherung"
ZIEL="${HAUSAKTE_SICHERUNG_ZIEL:-$STANDARD_ZIEL}"
STAGING="$DATEN/.sicherung"
STATUS="$DATEN/sicherung-status.json"
RESTIC_IMAGE="restic/restic:0.20.0"

status() { # erfolg(true/false) meldung [snapshot]
    local lokal=false
    case "$(realpath -m "$ZIEL")" in "$HOME"*|/home/*|/root*|/tmp*) lokal=true ;; esac
    local frei
    frei=$(df -BG --output=avail "$ZIEL" 2>/dev/null | tail -1 | tr -dc '0-9')
    mkdir -p "$DATEN"
    printf '{"zeit":"%s","erfolg":%s,"meldung":"%s","snapshot":"%s","ziel":"%s","lokal":%s,"frei_gb":%s}\n' \
        "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$1" "${2//\"/\'}" "${3:-}" "$ZIEL" "$lokal" "${frei:-null}" > "$STATUS.neu"
    mv "$STATUS.neu" "$STATUS"
}
abbruch() { echo "FEHLER: $1" >&2; status false "$1"; exit 1; }
trap 'status false "Sicherung abgebrochen (Zeile $LINENO)"' ERR

restic() {
    docker run --rm --user "$(id -u):$(id -g)" -e RESTIC_PASSWORD="$HAUSAKTE_SICHERUNG_PASSWORT" -e RESTIC_CACHE_DIR=/tmp \
        -v "$ZIEL:/repo" -v "$DATEN:/daten:ro" --hostname hausakte "$RESTIC_IMAGE" -r /repo "$@"
}

case "${1:-}" in
    --zeitplan)
        zeile="0 3 * * * cd $(pwd) && ./sichern.sh >> $HOME/hausakte-sicherung.log 2>&1"
        ( crontab -l 2>/dev/null | grep -v 'hausAkte\|hausakte.*sichern.sh' || true; echo "$zeile" ) | crontab -
        echo "Nächtliche Sicherung um 03:00 eingerichtet:"; crontab -l | grep sichern.sh
        exit 0 ;;
    --liste)
        restic snapshots; exit 0 ;;
esac

[ -n "${HAUSAKTE_SICHERUNG_PASSWORT:-}" ] || abbruch "Kein Sicherungspasswort. Bitte HAUSAKTE_SICHERUNG_PASSWORT in der .env eintragen."
if [ "$ZIEL" = "$STANDARD_ZIEL" ]; then
    mkdir -p "$ZIEL"
elif [ ! -d "$ZIEL" ] || [ ! -w "$ZIEL" ]; then
    abbruch "Sicherungsziel $ZIEL ist nicht erreichbar (Platte eingesteckt und eingehängt?)."
fi

echo "== Datenbank sichern"
mkdir -p "$STAGING"; chmod 700 "$STAGING"
docker compose exec -T db pg_dump -U hausakte -Fc hausakte > "$STAGING/datenbank.dump.neu" \
    || abbruch "Datenbank-Dump fehlgeschlagen (läuft der Container db?)."
mv "$STAGING/datenbank.dump.neu" "$STAGING/datenbank.dump"

echo "== Zertifizierungsstelle und Einstellungen sichern"
docker compose exec -T caddy tar -C /data -cf - . > "$STAGING/caddy.tar.neu" 2>/dev/null \
    && mv "$STAGING/caddy.tar.neu" "$STAGING/caddy.tar" || { rm -f "$STAGING/caddy.tar.neu"; echo "  (Caddy läuft nicht – übersprungen)"; }
[ -f .env ] && install -m 600 .env "$STAGING/env"

echo "== Dateien verschlüsselt sichern nach $ZIEL"
[ -f "$ZIEL/config" ] || restic init
snapshot=$(restic backup --tag hausakte --exclude /daten/tmp --exclude /daten/arbeit --json /daten \
    | grep '"message_type":"summary"' | sed 's/.*"snapshot_id":"\([^"]*\)".*/\1/')
restic forget --tag hausakte --keep-daily 7 --keep-weekly 4 --keep-monthly 12 --prune > /dev/null

trap - ERR
status true "Sicherung erfolgreich" "$snapshot"
echo "== Fertig: Sicherungsstand ${snapshot:0:8} in $ZIEL"
