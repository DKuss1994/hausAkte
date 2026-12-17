#!/bin/sh
# Legt den Scan-Benutzer mit der UID des Datenbesitzers an (damit hausAkte die Dateien lesen/löschen darf)
# und startet Samba mit genau einer Freigabe: \\<rechner>\scans → /scans (= daten/inbox).
set -eu
: "${SCAN_PASSWORT:?SCAN_PASSWORT fehlt}"
BENUTZER="${SCAN_BENUTZER:-scanner}"
UID_="${SCAN_UID:-1000}"; GID_="${SCAN_GID:-1000}"
getent group "$GID_" >/dev/null || addgroup -g "$GID_" scangruppe
getent passwd "$BENUTZER" >/dev/null || adduser -D -H -u "$UID_" -G "$(getent group "$GID_" | cut -d: -f1)" -s /sbin/nologin "$BENUTZER"
mkdir -p /scans && chown "$UID_:$GID_" /scans
cat > /etc/samba/smb.conf <<KONF
[global]
   workgroup = WORKGROUP
   server string = hausAkte Scans
   server role = standalone server
   server min protocol = ${SCAN_MIN_PROTOKOLL:-SMB2}
   ntlm auth = ntlmv2-only
   map to guest = Never
   disable netbios = yes
   smb ports = 445
   load printers = no
   printing = bsd
   printcap name = /dev/null
   log file = /dev/stdout
   log level = ${SCAN_LOGLEVEL:-1}

[scans]
   path = /scans
   valid users = $BENUTZER
   read only = no
   browseable = yes
   create mask = 0644
   directory mask = 0755
KONF
printf '%s\n%s\n' "$SCAN_PASSWORT" "$SCAN_PASSWORT" | smbpasswd -a -s "$BENUTZER" >/dev/null
exec smbd --foreground --no-process-group --debug-stdout
