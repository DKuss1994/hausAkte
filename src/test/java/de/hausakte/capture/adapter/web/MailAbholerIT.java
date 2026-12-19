package de.hausakte.capture.adapter.web;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import de.hausakte.IntegrationsTest;
import de.hausakte.archive.Ablage;
import de.hausakte.capture.application.ErfassungsDienst;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MailAbholerIT extends IntegrationsTest {

    @RegisterExtension
    static GreenMailExtension mail = new GreenMailExtension(ServerSetupTest.SMTP_IMAP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("familie@localhost", "familie@localhost", "geheim"));

    @Autowired ErfassungsDienst dienst;
    @Autowired Ablage ablage;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;

    MailAbholer abholer() {
        return new MailAbholer(dienst, jdbc, true, "127.0.0.1", ServerSetupTest.IMAP.getPort(), false, "familie@localhost", "geheim", "hausAkte");
    }

    Store postfach() throws Exception {
        Store s = Session.getInstance(new Properties()).getStore("imap");
        s.connect("127.0.0.1", ServerSetupTest.IMAP.getPort(), "familie@localhost", "geheim");
        return s;
    }

    void ablegen(Store s, String ordner, String betreff, MimeBodyPart... teile) throws Exception {
        Folder f = s.getFolder(ordner);
        if (!f.exists()) f.create(Folder.HOLDS_MESSAGES);
        var m = new MimeMessage(Session.getInstance(new Properties()));
        m.setFrom(new InternetAddress("rechnung@stadtwerke.example"));
        m.setSubject(betreff);
        var mp = new MimeMultipart();
        var text = new MimeBodyPart();
        text.setText("Anbei Ihre Rechnung.");
        mp.addBodyPart(text);
        for (var t : teile) mp.addBodyPart(t);
        m.setContent(mp);
        f.appendMessages(new Message[]{m});
    }

    MimeBodyPart pdf(String name, String inhalt) throws Exception {
        var t = new MimeBodyPart();
        t.setContent(("%PDF-1.7 " + inhalt).getBytes(), "application/pdf");
        t.setFileName(name);
        t.setDisposition(MimeBodyPart.ATTACHMENT);
        return t;
    }

    @Test
    void pdf_anhang_wird_uebernommen_und_die_mail_verschoben() throws Exception {
        try (Store s = postfach()) {
            ablegen(s, "hausAkte", "Ihre Rechnung", pdf("Rechnung_2026.pdf", "Rechnung " + System.nanoTime()));
            ablegen(s, "INBOX", "Bewerbung", pdf("Lebenslauf.pdf", "privat " + System.nanoTime())); // anderer Ordner: bleibt unberührt
            ablegen(s, "hausAkte", "Newsletter ohne Anhang");
        }

        assertThat(abholer().einmal()).isEqualTo(1);

        assertThat(ablage.neueste(20)).anySatisfy(d -> {
            assertThat(d.titel()).isEqualTo("Rechnung_2026");
            assertThat(d.erfasstVon()).isEqualTo("mail");
        });
        assertThat(ablage.neueste(20)).noneSatisfy(d -> assertThat(d.titel()).isEqualTo("Lebenslauf"));
        try (Store s = postfach()) {
            assertThat(anzahl(s, "hausAkte")).isZero();
            assertThat(anzahl(s, "hausAkte", "importiert")).isEqualTo(1);
            assertThat(anzahl(s, "hausAkte", "nicht übernommen")).isEqualTo(1);
            assertThat(anzahl(s, "INBOX")).isEqualTo(1);
        }
        assertThat(abholer().einmal()).isZero(); // nichts doppelt
    }

    int anzahl(Store s, String ordner, String... unter) throws Exception {
        Folder f = s.getFolder(ordner);
        for (String u : unter) f = f.getFolder(u); // Trennzeichen je Server verschieden („/“ oder „.“)
        f.open(Folder.READ_ONLY);
        try {
            return f.getMessageCount();
        } finally {
            f.close(false);
        }
    }

    @Test
    void automatisch_ist_standardmaessig_aus_und_umschaltbar() throws Exception {
        var a = abholer();
        assertThat(a.automatisch()).isFalse();
        a.automatischSetzen(true);
        assertThat(a.automatisch()).isTrue();
        a.automatischSetzen(false);
        // Seite „Hochladen“ zeigt den Knopf nur, wenn Zugangsdaten eingetragen sind (in Tests nicht)
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/hochladen")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("daniel")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("Mail-Abruf ist noch nicht eingerichtet")));
    }

    @Test
    void logos_und_eingebettete_bilder_sind_keine_dokumente() {
        assertThat(MailAbholer.uebernehmen("logo.png", "image/png", "inline", 200_000)).isFalse();
        assertThat(MailAbholer.uebernehmen("signatur.jpg", "image/jpeg", "attachment", 8_000)).isFalse();
        assertThat(MailAbholer.uebernehmen("Brief.jpg", "image/jpeg", "attachment", 400_000)).isTrue();
        assertThat(MailAbholer.uebernehmen("Rechnung.pdf", "application/octet-stream", "attachment", 10)).isTrue();
        assertThat(MailAbholer.uebernehmen("kalender.ics", "text/calendar", "attachment", 1_000)).isFalse();
    }
}
