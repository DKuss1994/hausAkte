#!/usr/bin/env bash
# Sucht vor dem Veröffentlichen nach persönlichen Angaben (Namen, Adresse, Nummern …) im Repository.
#   deploy/vor-veroeffentlichung-pruefen.sh <wortliste>
# Die Wortliste enthält einen Begriff pro Zeile (Groß-/Kleinschreibung egal, # = Kommentar) und liegt AUSSERHALB
# des Repositorys – sonst würde sie selbst mit veröffentlicht. Exit-Code 1, wenn etwas gefunden wurde.
set -euo pipefail
liste="${1:?Wortliste fehlt, z. B. ~/meine-verbotenen-woerter.txt}"
cd "$(dirname "$0")/.."
[ -f "$liste" ] || { echo "Wortliste $liste gibt es nicht." >&2; exit 2; }
case "$(realpath "$liste")" in "$(pwd)"/*) echo "Die Wortliste liegt im Repository – bitte woanders ablegen." >&2; exit 2 ;; esac
funde=0
while IFS= read -r wort || [ -n "$wort" ]; do
    wort="${wort%%#*}"; wort="$(echo "$wort" | xargs)"
    [ -n "$wort" ] || continue
    if grep -rIniF --exclude-dir=.git --exclude-dir=target --exclude-dir=daten --exclude-dir=private -- "$wort" . ; then
        funde=$((funde + 1))
    fi
done < "$liste"
if [ "$funde" -gt 0 ]; then echo "== $funde Begriffe gefunden – bitte vor dem Veröffentlichen entfernen."; exit 1; fi
echo "== Sauber: keiner der Begriffe kommt vor."
