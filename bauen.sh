#!/usr/bin/env bash
# Baut alles und startet hausAkte neu: Werkzeug-Image, JAR (mit allen Tests), Container.
set -euo pipefail
cd "$(dirname "$0")"
docker build -t hausakte-werkzeuge:latest deploy/werkzeuge
./mvnw -B verify
docker compose up -d --build
