#!/usr/bin/env bash
# Datensicherung von hausAkte: Datenbank + Dateien + lokale Zertifizierungsstelle + .env, verschlüsselt mit restic.
#   ./sichern.sh              Sicherung jetzt ausführen
#   ./sichern.sh --zeitplan   nächtliche Sicherung (03:00) per crontab einrichten
#   ./sichern.sh --liste      vorhandene Sicherungsstände anzeigen
#   ./sichern.sh --pruefen    Sicherung auf Beschädigung prüfen (restic check, 10 % der Daten gelesen) – wöchentlich
#   ./sichern.sh --probe      Probe-Wiederherstellung des neuesten Stands in eine Wegwerf-Datenbank – monatlich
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

pruefstatus() { # datei art erfolg(true/false) meldung
    mkdir -p "$DATEN"
    printf '{"zeit":"%s","art":"%s","erfolg":%s,"meldung":"%s"}\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$2" "$3" "${4//\"/\'}" > "$1.neu"
    mv "$1.neu" "$1"
}

pruefen() {
    local datei="$DATEN/sicherung-pruefung.json" ausgabe
    trap 'pruefstatus "$datei" check false "Prüfung abgebrochen (Zeile $LINENO)"' ERR
    [ -f "$ZIEL/config" ] || { pruefstatus "$datei" check false "Keine Sicherung in $ZIEL gefunden."; exit 1; }
    echo "== Sicherung prüfen (Struktur + 10 % der Daten lesen)"
    if ausgabe=$(restic check --read-data-subset=10% 2>&1); then
        pruefstatus "$datei" check true "Sicherung unbeschädigt (restic check, 10 % der Daten gelesen)"
        echo "== Fertig: unbeschädigt"
    else
        echo "$ausgabe" >&2
        pruefstatus "$datei" check false "restic check meldet Fehler: $(echo "$ausgabe" | grep -i -m1 -E 'error|fehler|fatal' | tr -d '\n' | cut -c1-200)"
        exit 1
    fi
}

probe() {
    local datei="$DATEN/sicherung-probe.json" temp db
    temp="$(mktemp -d "${DATEN%/*}/.sicherungsprobe-XXXX")"
    db="hausakte-probe-$$"
    aufraeumen_probe() { docker rm -f "$db" > /dev/null 2>&1 || true; rm -rf "$temp"; }
    fehler() { pruefstatus "$datei" probe false "$1"; echo "FEHLER: $1" >&2; aufraeumen_probe; exit 1; }
    trap 'fehler "Probe-Wiederherstellung abgebrochen (Zeile $LINENO)"' ERR
    [ -f "$ZIEL/config" ] || fehler "Keine Sicherung in $ZIEL gefunden."

    echo "== Neuesten Stand entpacken"
    local zeit
    zeit=$(restic snapshots --tag hausakte --latest 1 --json | grep -o '"time":"[^"]*"' | head -1 | cut -d'"' -f4)
    [ -n "$zeit" ] || fehler "Kein Sicherungsstand gefunden."
    docker run --rm --user "$(id -u):$(id -g)" -e RESTIC_PASSWORD="$HAUSAKTE_SICHERUNG_PASSWORT" -e RESTIC_CACHE_DIR=/tmp \
        -v "$ZIEL:/repo:ro" -v "$temp:/ziel" "$RESTIC_IMAGE" -r /repo restore latest --tag hausakte --no-lock --target /ziel > /dev/null \
        || fehler "Entpacken fehlgeschlagen."
    [ -s "$temp/daten/.sicherung/datenbank.dump" ] || fehler "Im Sicherungsstand fehlt der Datenbank-Dump."

    echo "== Datenbank in Wegwerf-Container einspielen"
    docker run -d --name "$db" -e POSTGRES_USER=hausakte -e POSTGRES_PASSWORD=probe postgres:17-alpine > /dev/null
    for i in $(seq 1 60); do
        [ "$(docker exec "$db" psql -U hausakte -d postgres -tAc "select extract(epoch from now() - pg_postmaster_start_time()) > 3" 2>/dev/null)" = "t" ] && break
        sleep 1
    done
    docker exec -i "$db" pg_restore -U hausakte -d hausakte --no-owner < "$temp/daten/.sicherung/datenbank.dump" 2> "$temp/restore.log" \
        || fehler "Datenbank ließ sich nicht einspielen: $(head -c 200 "$temp/restore.log" | tr -d '\n')"
    local gesichert lebend
    gesichert=$(docker exec "$db" psql -U hausakte -tAc "select count(*) from dokument")
    lebend=$(docker compose exec -T db psql -U hausakte -tAc "select count(*) from dokument where erfasst_am <= '$zeit'")
    # Nach der Sicherung gelöschte Dokumente fehlen nur im Live-System – gesichert darf also mehr, aber nie weniger sein
    [ "$gesichert" -gt 0 ] && [ "$gesichert" -ge "$lebend" ] \
        || fehler "Datenbank unvollständig: $gesichert Dokumente in der Sicherung, $lebend erwartet."

    echo "== Stichprobe der Dateien vergleichen"
    local geprueft=0 abweichend=0 rel
    while IFS= read -r rel; do
        [ -f "$DATEN/$rel" ] || continue
        geprueft=$((geprueft + 1))
        [ "$(sha256sum < "$temp/daten/$rel")" = "$(sha256sum < "$DATEN/$rel")" ] || abweichend=$((abweichend + 1))
    done < <(cd "$temp/daten" && find originals -type f 2>/dev/null | shuf -n 20)
    [ "$abweichend" -eq 0 ] || fehler "$abweichend von $geprueft Originaldateien weichen ab."

    trap - ERR
    aufraeumen_probe
    pruefstatus "$datei" probe true "Probe-Wiederherstellung erfolgreich: $gesichert Dokumente, $geprueft Originale stichprobenartig identisch"
    echo "== Fertig: $gesichert Dokumente, $geprueft Dateien geprüft"
}

case "${1:-}" in
    --zeitplan)
        ich="cd $(pwd) && ./sichern.sh"
        ( crontab -l 2>/dev/null | grep -v 'hausAkte\|hausakte.*sichern.sh' || true
          echo "0 3 * * * $ich >> $HOME/hausakte-sicherung.log 2>&1"
          echo "0 4 * * 0 $ich --pruefen >> $HOME/hausakte-sicherung.log 2>&1"
          echo "30 4 1 * * $ich --probe >> $HOME/hausakte-sicherung.log 2>&1" ) | crontab -
        echo "Eingerichtet: Sicherung täglich 03:00, Prüfung sonntags 04:00, Probe-Wiederherstellung am 1. des Monats 04:30"
        crontab -l | grep sichern.sh
        exit 0 ;;
    --liste)
        restic snapshots; exit 0 ;;
    --pruefen)
        [ -n "${HAUSAKTE_SICHERUNG_PASSWORT:-}" ] || { echo "FEHLER: HAUSAKTE_SICHERUNG_PASSWORT fehlt." >&2; exit 1; }
        trap - ERR; pruefen; exit 0 ;;
    --probe)
        [ -n "${HAUSAKTE_SICHERUNG_PASSWORT:-}" ] || { echo "FEHLER: HAUSAKTE_SICHERUNG_PASSWORT fehlt." >&2; exit 1; }
        trap - ERR; probe; exit 0 ;;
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
