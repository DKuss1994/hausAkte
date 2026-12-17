package de.hausakte.archive.adapter.web;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.domain.Exportnamen;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Baut ZIP-Exporte: je Dokument das durchsuchbare PDF (sonst das erste Original) plus Übersicht.csv. */
@Component
class ZipPaket {

    /** @param ordner Unterordner im ZIP; @param spalten zusätzliche Angaben für die Übersicht (z. B. Person, Art) */
    record Eintrag(DokumentId id, List<String> ordner, LocalDate datum, String titel, List<String> spalten) {
    }

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private final AblageDienst ablage;
    private final Path daten;

    ZipPaket(AblageDienst ablage, @Value("${hausakte.daten.verzeichnis}") Path daten) {
        this.ablage = ablage;
        this.daten = daten.toAbsolutePath().normalize();
    }

    ResponseEntity<StreamingResponseBody> antwort(String dateiname, List<String> spaltennamen, List<Eintrag> eintraege) {
        StreamingResponseBody body = aus -> {
            try (var zip = new ZipOutputStream(aus, StandardCharsets.UTF_8)) {
                var namen = new Exportnamen();
                var liste = new StringBuilder("﻿").append(String.join(";", spaltennamen)).append(spaltennamen.isEmpty() ? "" : ";")
                        .append("datum;titel;datei\r\n");
                for (Eintrag e : eintraege) {
                    Optional<Path> datei = datei(e.id());
                    if (datei.isEmpty()) continue;
                    String name = namen.datei(e.ordner(), e.datum(), e.titel(), Exportnamen.endung(datei.get().toString()));
                    zip.putNextEntry(new ZipEntry(name));
                    Files.copy(datei.get(), zip);
                    zip.closeEntry();
                    for (String s : e.spalten()) liste.append(feld(s)).append(';');
                    liste.append(TAG.format(e.datum())).append(';').append(feld(e.titel())).append(';').append(feld(name)).append("\r\n");
                }
                zip.putNextEntry(new ZipEntry("Übersicht.csv"));
                zip.write(liste.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        };
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(dateiname, StandardCharsets.UTF_8).build().toString())
                .body(body);
    }

    private Optional<Path> datei(DokumentId id) {
        return ablage.finde(id).flatMap(d -> {
            String relativ = d.pdfPfad() != null ? d.pdfPfad() : d.originale().isEmpty() ? null : d.originale().getFirst().pfad();
            if (relativ == null) return Optional.empty();
            Path p = daten.resolve(relativ).normalize();
            return p.startsWith(daten) && Files.isRegularFile(p) ? Optional.of(p) : Optional.empty();
        });
    }

    private static String feld(String s) {
        String t = s == null ? "" : s.replace('\n', ' ');
        return t.contains(";") || t.contains("\"") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }
}
