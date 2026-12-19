# Werkzeug-Basis für hausAkte: Java 21 + OCR- und Bildwerkzeuge.
# Wird von der App (../../Dockerfile) und von den Adapter-Tests (Testcontainers) gleichermaßen benutzt.
FROM eclipse-temurin:21-jre-noble

RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      tesseract-ocr tesseract-ocr-deu tesseract-ocr-osd \
      ocrmypdf img2pdf unpaper poppler-utils libheif-examples curl ca-certificates \
 && rm -rf /var/lib/apt/lists/*

# HEIC (iPhone): libheif braucht ab Ubuntu 24.04 eigene Plugins – Decoder für den Betrieb, Encoder für die Tests
RUN apt-get update \
 && apt-get install -y --no-install-recommends libheif-plugin-libde265 libheif-plugin-x265 \
 && rm -rf /var/lib/apt/lists/*

# Büro-Dateien (Excel, Word, CSV) → PDF; ohne Oberfläche, mit gängigen Schriften für eine ordentliche Darstellung
RUN apt-get update \
 && apt-get install -y --no-install-recommends libreoffice-calc-nogui libreoffice-writer-nogui fonts-liberation fonts-dejavu-core \
 && rm -rf /var/lib/apt/lists/* \
 && soffice --version

# Genauigkeit vor Geschwindigkeit: das genauere "tessdata_best"-Modell für Deutsch statt des schnellen Standards.
ADD https://github.com/tesseract-ocr/tessdata_best/raw/main/deu.traineddata /usr/share/tesseract-ocr/5/tessdata/deu.traineddata
RUN chmod 644 /usr/share/tesseract-ocr/5/tessdata/deu.traineddata \
 && tesseract --version | head -1 && tesseract --list-langs
