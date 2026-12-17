# ADR-0002: HTTPS im Heimnetz über Caddy mit lokaler CA
Status: vorgeschlagen · 15.12.2026

## Kontext
Kamera im Browser (`getUserMedia`), Service Worker, PWA-Installation und Share Target funktionieren **nur in einem
sicheren Kontext** (HTTPS oder localhost). `http://192.168.178.10:8080` reicht dafür am Handy nicht.

## Entscheidung
Caddy als Reverse Proxy mit `tls internal` (eigene lokale CA, kein Let's Encrypt, kein Internet).
Hostname `ablage.fritz.box` (oder fester DNS-Eintrag in der Fritz!Box). Das Root-Zertifikat wird einmalig auf
jedem Handy/PC installiert (Anleitung im README). Caddy lauscht nur auf der LAN-IP, die App nur intern.

## Alternativen
- mkcert: gleiches Prinzip, aber Zertifikatserneuerung manuell.
- Nur HTTP + `<input type="file" capture>`: geht ohne Zertifikat, aber ohne Live-Kamera, PWA und Share Target.

## Folgen
Einmaliger Aufwand pro Gerät (Zertifikat installieren, unter iOS zusätzlich „Vollständig vertrauen“).
