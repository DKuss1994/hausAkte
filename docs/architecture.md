# Architektur hausAkte

## C4 – Kontext

```mermaid
C4Context
    title Systemkontext – hausAkte (nur Heimnetz)
    Person(daniel, "Daniel", "Admin; scannt per Handy, prüft, exportiert")
    Person(frau, "Partnerin", "Mitglied; eigene und geteilte Dokumente")
    System(ablage, "hausAkte", "Scannen, OCR, Erkennung, Einsortierung, Suche, Export")
    System_Ext(scanner, "Netzwerkscanner (optional)", "legt Dateien in /data/inbox")
    System_Ext(nas, "Externe Platte / NAS", "verschlüsselte Backup-Kopie")
    Rel(daniel, ablage, "PWA über HTTPS im WLAN")
    Rel(frau, ablage, "PWA über HTTPS im WLAN")
    Rel(scanner, ablage, "SMB/Dateiablage")
    Rel(ablage, nas, "Backup (restic, verschlüsselt)")
```

Kein Pfeil verlässt das Heimnetz: keine Cloud, keine CDNs, keine Telemetrie, kein Web-Push-Dienst.

## C4 – Container

```mermaid
C4Container
    title Container – Docker Compose auf hausakte-server (192.168.178.10)
    Person(user, "Familienmitglied", "Smartphone / PC")
    System_Boundary(host, "hausakte-server") {
        Container(caddy, "Caddy", "Reverse Proxy", "TLS mit lokaler CA (tls internal), nur LAN")
        Container(app, "hausakte-app", "Java 21, Spring Boot 4, Thymeleaf+HTMX", "Web-UI, REST, Pipeline-Worker, OpenCV, Tesseract/OCRmyPDF, libheif")
        ContainerDb(db, "PostgreSQL 17", "FTS german, pg_trgm, unaccent", "Metadaten, Felder, Jobs, Events, Audit")
        Container(files, "/data", "Dateisystem (LUKS)", "originals, pdf, thumbs, exports, inbox")
        Container(ollama, "Ollama", "nativ auf dem Host, GTX 970", "Klassifizierung, Extraktion, Zusammenfassung")
    }
    Rel(user, caddy, "HTTPS :443")
    Rel(caddy, app, "HTTP :8080 (intern)")
    Rel(app, db, "JDBC")
    Rel(app, files, "Dateizugriff")
    Rel(app, ollama, "HTTP :11434 über docker0 (172.17.0.1)")
```

## Komponenten / Module (hexagonal)

```mermaid
flowchart LR
    subgraph Adapter_in[Eingehende Adapter]
        WEB[Web UI / HTMX]
        INBOX[Inbox-Watcher]
        SHARE[PWA Share Target]
    end
    subgraph Kern[Domänenkern – reines Java]
        CAP[capture]
        PROC[processing]
        CLS[classification]
        EXT[extraction]
        CLR[clarification]
        ARC[archive]
        SUM[summary]
        EXP[export]
        IDN[identity]
        PRF[profile]
        SH[(shared kernel:<br/>Geldbetrag, Konfidenz,<br/>Zeitraum, IDs)]
    end
    subgraph Adapter_out[Ausgehende Adapter]
        CV[OpenCV]
        OCR[Tesseract / OCRmyPDF]
        LLM[Ollama-Client]
        PG[(PostgreSQL / JPA)]
        FS[Dateispeicher]
        CSV[CSV / ICS / ZIP]
    end
    WEB --> CAP & ARC & CLR & EXP
    INBOX --> CAP
    SHARE --> CAP
    CAP -- DocumentScanned --> PROC
    PROC -- OcrCompleted --> CLS
    CLS -- DocumentClassified --> EXT
    CLS -- ClarificationRequested --> CLR
    CLR -- ClarificationAnswered --> CLS & EXT
    EXT -- FieldsExtracted --> ARC
    ARC -- DocumentFiled --> SUM
    PROC -.Port.-> CV & OCR
    CLS -.Port.-> LLM
    EXT -.Port.-> LLM
    SUM -.Port.-> LLM
    ARC -.Port.-> PG & FS
    EXP -.Port.-> CSV
```

Regeln (per ArchUnit/Modulith geprüft):
1. `..domain..` hängt nur von `java.*` und dem Shared Kernel ab – kein Spring, JPA, OpenCV, Jackson.
2. `..application..` (Use Cases) kennt Domäne und Ports, keine Adapter.
3. `..adapter..` implementiert Ports; nur Adapter dürfen Frameworks importieren.
4. Module sprechen über ihre öffentliche API (`<modul>.api`) oder Domain Events, keine Zyklen.
