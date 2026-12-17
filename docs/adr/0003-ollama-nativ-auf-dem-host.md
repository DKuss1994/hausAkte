# ADR-0003: Ollama läuft nativ auf dem Host statt im Container
Status: vorgeschlagen · 15.12.2026 (Abweichung von der Vorgabe „eigener Container“)

## Kontext
Ollama 0.40 ist bereits nativ installiert und nutzt die GTX 970 (getestet: `100% GPU`). Für GPU im Container
fehlt das nvidia-container-toolkit. Der RAM (7,2 GB) erlaubt keine zweite Ollama-Instanz.

## Entscheidung
Die App spricht den Host-Ollama über eine kleine Brücke an (Compose-Dienst `ollama-bruecke`, socat im Host-Netz):
sie lauscht nur auf `172.17.0.1:11435` (docker0) und leitet an `127.0.0.1:11434` weiter. Ollama selbst bleibt
unverändert auf localhost – keine Root-Rechte nötig, nichts ist im WLAN erreichbar. Modell per `HAUSAKTE_LLM_MODELL`.

## Alternative
nvidia-container-toolkit installieren und Ollama als Compose-Service betreiben (sauberer gekapselt). Ein Compose-Profil
`ollama-container` liefere ich trotzdem mit, falls du das später willst.

## Folgen
+ GPU sofort nutzbar, vorhandene Modelle bleiben. − Ollama-Updates laufen außerhalb von Compose.
