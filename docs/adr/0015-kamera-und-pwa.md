# ADR-0015: Kamera über die Handy-Kamera-App, PWA ohne Dokument-Cache

**Status:** angenommen (15.12.2026)

## Kontext
Am Handy sollen Dokumente direkt aus der App fotografiert werden – mehrseitig, mit sofortigem Hinweis bei
unscharfen oder dunklen Fotos. Die App soll auf dem Startbildschirm liegen. Gehaltsdaten dürfen nicht
unkontrolliert auf dem Handy liegen bleiben.

## Entscheidung
- **Aufnahme über `<input type="file" capture="environment">`** statt eigenem Kamerabild (`getUserMedia`):
  Die Kamera-App des Handys liefert volle Auflösung, Autofokus, Blitz und HDR. Kein eigener Kameracode.
- **Qualitätsprüfung auf dem Server** (`Bildqualitaet`, testgetrieben): Das Handy schickt eine auf 1000 px
  verkleinerte Fassung und die Originalmaße. Gemessen werden Laplace-Varianz (Schärfe, Grenze 150 – echte
  Fotos 316–1757, leicht verwischte < 135), 90-%-Helligkeit (dunkel < 90), Anteil fast weißer Pixel
  (überbelichtet > 60 %) und die kürzere Kante (< 1200 px).
- **Eine Aufnahme = ein Dokument** mit mehreren Originalen; keine Stapelprüfung, keine Doppel-OCR.
  Dublette einer Seite → ganze Aufnahme wird gemeldet (bewusst überschreibbar).
- **Fotos bleiben bis zum Speichern nur im Arbeitsspeicher der Seite**, nicht im Handy-Speicher der App.
- **Service Worker cached nur `/css/`, `/js/`, `/icons/`**. Seiten, Dokumente, Vorschaubilder, Suche und
  Exporte werden nie abgefangen oder zwischengespeichert. Kein Offline-Modus, keine Push-Nachrichten (ADR-0009).
- Manifest, Symbole und `/sw.js` sind ohne Anmeldung abrufbar (Browser holen das Manifest ohne Cookies).

## Folgen
- Installierbar nur über HTTPS mit vertrautem Zertifikat (ADR-0002) – auf den Handys ist die lokale CA installiert.
- Ohne JavaScript funktioniert die Seite weiter (mehrere Fotos in einem Formular).
