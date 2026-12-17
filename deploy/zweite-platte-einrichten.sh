#!/usr/bin/env bash
# Richtet eine zweite (eingebaute) Festplatte als Sicherungsziel ein: ext4, fest eingehängt unter /mnt/sicherung.
# Die Sicherung selbst ist mit restic verschlüsselt – die Platte braucht keine eigene Verschlüsselung.
#   sudo deploy/zweite-platte-einrichten.sh /dev/sdb1 <benutzer>
# ACHTUNG: Alles auf der angegebenen Partition wird gelöscht. Vorher wird der Inhalt angezeigt und nachgefragt.
set -euo pipefail

PARTITION="${1:?Partition fehlt, z. B. /dev/sdb1}"
BENUTZER="${2:?Benutzer fehlt, z. B. daniel}"
ZIEL=/mnt/sicherung
LABEL=sicherung

[ "$(id -u)" -eq 0 ] || { echo "Bitte mit sudo starten."; exit 1; }
[ -b "$PARTITION" ] || { echo "$PARTITION gibt es nicht."; exit 1; }
id "$BENUTZER" > /dev/null

# Schutz: niemals die Systemplatte
SYSTEM=$(lsblk -no PKNAME "$(findmnt -no SOURCE /)")
PLATTE=$(lsblk -no PKNAME "$PARTITION")
[ "$PLATTE" != "$SYSTEM" ] || { echo "$PARTITION liegt auf der Systemplatte – Abbruch."; exit 1; }
if findmnt -S "$PARTITION" > /dev/null; then echo "$PARTITION ist eingehängt – bitte erst aushängen."; exit 1; fi

echo "== Platte: $(lsblk -dno MODEL,SIZE "/dev/$PLATTE")   Partition: $PARTITION ($(lsblk -no FSTYPE,SIZE "$PARTITION"))"
echo "== Inhalt (oberste Ebene, nur lesend eingehängt):"
BLICK=$(mktemp -d)
if mount -o ro "$PARTITION" "$BLICK" 2>/dev/null; then
    ls -la "$BLICK" | head -40
    df -h "$BLICK" | tail -1
    umount "$BLICK"
else
    echo "   (nicht lesbar)"
fi
rmdir "$BLICK"
echo
read -r -p "ALLES auf $PARTITION löschen und als Sicherungsplatte einrichten? Zum Bestätigen LÖSCHEN eingeben: " antwort
[ "$antwort" = "LÖSCHEN" ] || { echo "Abgebrochen – nichts verändert."; exit 1; }

echo "== Formatieren (ext4)"
wipefs -a "$PARTITION"
mkfs.ext4 -q -L "$LABEL" "$PARTITION"
UUID=$(blkid -s UUID -o value "$PARTITION")

echo "== Fest einhängen unter $ZIEL"
mkdir -p "$ZIEL"
sed -i "\#[[:space:]]$ZIEL[[:space:]]#d" /etc/fstab
# nofail: Rechner startet auch, wenn die Platte einmal fehlt
echo "UUID=$UUID $ZIEL ext4 defaults,noatime,nofail,x-systemd.device-timeout=10s 0 2" >> /etc/fstab
systemctl daemon-reload
mount "$ZIEL"
install -d -o "$BENUTZER" -g "$BENUTZER" -m 700 "$ZIEL/hausakte"

echo "== Fertig: $(df -h "$ZIEL" | tail -1)"
