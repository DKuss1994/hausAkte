# ADR-0009: Hinweise ohne fremden Push-Dienst
Status: vorgeschlagen · 15.12.2026

## Kontext
Web Push läuft technisch immer über den Push-Dienst des Browserherstellers (Google FCM, Apple, Mozilla).
Das widerspricht „nichts verlässt den Rechner“ (auch wenn der Inhalt verschlüsselt wäre).

## Entscheidung
Hinweise („3 Dokumente fertig, 1 braucht deine Antwort“) als Badge/Banner in der PWA, aktualisiert per
Server-Sent Events bzw. beim Öffnen, plus App-Badge (`navigator.setAppBadge`) solange die PWA aktiv ist.

## Option später
Selbst gehostetes ntfy im LAN (Android-App ohne Firebase möglich), falls echte Benachrichtigungen bei
geschlossener App gewünscht sind.
