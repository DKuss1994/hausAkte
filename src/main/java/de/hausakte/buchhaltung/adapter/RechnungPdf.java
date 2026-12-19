package de.hausakte.buchhaltung.adapter;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import de.hausakte.buchhaltung.application.Buchhaltung;
import de.hausakte.buchhaltung.domain.Rechnung;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Rechnung als PDF: Thymeleaf-Vorlage (pdf/rechnung.html) → HTML → PDF (openhtmltopdf). */
@Component
class RechnungPdf implements Buchhaltung.PdfErzeuger {

    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private final ITemplateEngine vorlagen;

    RechnungPdf(ITemplateEngine vorlagen) {
        this.vorlagen = vorlagen;
    }

    @Override
    public byte[] pdf(Rechnung r, Rechnung.Firma firma, Rechnung storniert) {
        var c = new Context(Locale.GERMANY);
        c.setVariable("r", r);
        c.setVariable("firma", firma);
        c.setVariable("storniert", storniert);
        c.setVariable("stornoDatum", storniert == null || storniert.rechnungsdatum() == null ? "" : DATUM.format(storniert.rechnungsdatum()));
        c.setVariable("titel", storniert == null ? "Rechnung" : "Stornorechnung");
        c.setVariable("datum", r.rechnungsdatum() == null ? "" : DATUM.format(r.rechnungsdatum()));
        c.setVariable("hinweis19", Rechnung.Firma.HINWEIS_19);
        c.setVariable("fmt", new BuchhaltungController.Format());
        String html = vorlagen.process("pdf/rechnung", c);
        try (var aus = new ByteArrayOutputStream()) {
            new PdfRendererBuilder().useFastMode().withHtmlContent(html, null).toStream(aus).run();
            return aus.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
