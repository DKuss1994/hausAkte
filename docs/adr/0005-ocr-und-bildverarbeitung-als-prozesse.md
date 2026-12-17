# ADR-0005: OCR über Tesseract-/OCRmyPDF-CLI, Bildverarbeitung mit OpenCV (openpnp)
Status: angenommen · 15.12.2026 (umgesetzt in Schnitt 2)

## Entscheidung
- **Werkzeug-Image** `deploy/werkzeuge/Dockerfile` (Temurin 21 JRE auf Ubuntu 24.04) mit Tesseract 5.3, OCRmyPDF 15,
  img2pdf, poppler-utils, unpaper, libheif inkl. HEVC-Plugins. Die App baut darauf auf; **Tests nutzen dasselbe Image**
  als Testcontainer (gleicher Pfad im Container wie auf dem Host) – getestet wird also genau das, was läuft.
- **Genauigkeit:** Statt des schnellen Standardmodells das deutsche **tessdata_best**-Modell (LSTM).
- Werkzeuge laufen als Prozesse (`Befehlsausfuehrer`), kein Tess4J: keine JNA-/Native-Konflikte, Zeitlimits einfach.
- **OpenCV** über `org.openpnp:opencv` (native Bibliotheken im JAR) für Blatt finden, Entzerren, Drehen, Varianten,
  Schärfe-/Helligkeitsmessung.
- **Pipeline je Seite:** messen → Blatt finden und entzerren → Ausrichtung (Tesseract OSD) → 3 Varianten
  (normalisiert/Schatten entfernt, schwarz-weiß, CLAHE-Kontrast) auf A4@300 dpi → OCR je Variante mit psm 3 und 6
  → beste Lesung (meiste sicher erkannte Zeichen). Digitale PDFs mit Textebene werden ohne OCR übernommen.
- Durchsuchbares PDF: img2pdf + OCRmyPDF aus den normalisierten Seitenbildern.

## Folgen
- Das Werkzeug-Image ist ca. 950 MB groß (davon ~450 MB Java-Basis). Plattenplatz ist reichlich vorhanden.
- Eine Seite braucht auf dem i5-7600K mehrere Minuten (6 OCR-Läufe + PDF). Gewollt: Genauigkeit vor Geschwindigkeit.
