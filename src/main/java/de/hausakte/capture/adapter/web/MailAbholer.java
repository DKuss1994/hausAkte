package de.hausakte.capture.adapter.web;

import de.hausakte.capture.application.Eingang;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.capture.application.ErfassungsErgebnis;
import jakarta.mail.Address;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.MimeUtility;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/**
 * Holt Dokumente aus einem eigenen Mail-Ordner (z. B. „hausAkte“ bei web.de) per IMAP ab: PDF- und Bild-Anhänge werden
 * wie ein Upload verarbeitet, die Mail danach in den Unterordner „importiert“ verschoben (ohne brauchbaren Anhang:
 * „nicht übernommen“). Nur dieser eine Ordner wird gelesen – nie das übrige Postfach.
 *
 * <p>Standard: nur auf Knopfdruck (Seite „Hochladen“). Automatisch alle paar Minuten nur, wenn dort eingeschaltet.
 */
@Component
class MailAbholer {

    private static final Logger LOG = LoggerFactory.getLogger(MailAbholer.class);
    static final String BENUTZER = "mail";
    static final long MIN_BILD_BYTES = 30_000; // kleinere Bilder sind Logos/Signaturen

    private final ErfassungsDienst dienst;
    private final boolean aktiv;
    private final org.springframework.jdbc.core.simple.JdbcClient jdbc;
    static final String AUTOMATISCH = "mail.automatisch";
    private final String host, benutzer, passwort, ordner;
    private final int port;
    private final boolean ssl;

    MailAbholer(ErfassungsDienst dienst, org.springframework.jdbc.core.simple.JdbcClient jdbc,
                @Value("${hausakte.mail.aktiv:false}") boolean aktiv,
                @Value("${hausakte.mail.host:imap.web.de}") String host,
                @Value("${hausakte.mail.port:993}") int port,
                @Value("${hausakte.mail.ssl:true}") boolean ssl,
                @Value("${hausakte.mail.benutzer:}") String benutzer,
                @Value("${hausakte.mail.passwort:}") String passwort,
                @Value("${hausakte.mail.ordner:hausAkte}") String ordner) {
        this.dienst = dienst;
        this.jdbc = jdbc;
        this.aktiv = aktiv && !benutzer.isBlank() && !passwort.isBlank();
        this.host = host;
        this.port = port;
        this.ssl = ssl;
        this.benutzer = benutzer;
        this.passwort = passwort;
        this.ordner = ordner;
        if (aktiv && !this.aktiv) LOG.warn("Mail-Abholung: Benutzer oder Passwort fehlt – abgeschaltet.");
    }

    /** Zugangsdaten sind eingetragen. */
    boolean eingerichtet() {
        return aktiv;
    }

    boolean automatisch() {
        return jdbc.sql("select wert from einstellung where schluessel = :s").param("s", AUTOMATISCH).query(String.class)
                .optional().map("true"::equals).orElse(false);
    }

    void automatischSetzen(boolean an) {
        jdbc.sql("""
                        insert into einstellung (schluessel, wert) values (:s, :w)
                        on conflict (schluessel) do update set wert = excluded.wert, geaendert_am = now()""")
                .param("s", AUTOMATISCH).param("w", String.valueOf(an)).update();
    }

    @Scheduled(fixedDelayString = "${hausakte.mail.intervall:5m}", initialDelayString = "90s")
    void regelmaessig() {
        if (!aktiv || !automatisch()) return;
        try {
            einmal();
        } catch (MessagingException | IOException e) {
            LOG.warn("Mail-Abholung fehlgeschlagen: {}", e.getMessage());
        }
    }

    /** Ein Durchgang. Liefert die Zahl übernommener Anhänge. */
    synchronized int einmal() throws MessagingException, IOException {
        var props = new Properties();
        String protokoll = ssl ? "imaps" : "imap";
        props.put("mail.store.protocol", protokoll);
        props.put("mail." + protokoll + ".connectiontimeout", "20000");
        props.put("mail." + protokoll + ".timeout", "60000");
        int uebernommen = 0;
        try (Store store = Session.getInstance(props).getStore(protokoll)) {
            store.connect(host, port, benutzer, passwort);
            Folder eingang = store.getFolder(ordner);
            if (!eingang.exists()) {
                LOG.warn("Mail-Abholung: Ordner „{}“ gibt es nicht.", ordner);
                return 0;
            }
            Folder importiert = unterordner(eingang, "importiert");
            Folder nichtUebernommen = unterordner(eingang, "nicht übernommen");
            eingang.open(Folder.READ_WRITE);
            try {
                for (Message m : eingang.getMessages()) {
                    if (m.isSet(Flags.Flag.DELETED)) continue;
                    var anhaenge = new ArrayList<Anhang>();
                    sammeln(m, anhaenge);
                    int gespeichert = 0;
                    for (Anhang a : anhaenge) {
                        var ergebnisse = dienst.erfasse(new Eingang(a.name(), new ByteArrayInputStream(a.inhalt()), Optional.empty(),
                                false, BENUTZER, null, 0));
                        if (ergebnisse.stream().noneMatch(e -> e.art() == ErfassungsErgebnis.Art.ABGELEHNT)) gespeichert++;
                    }
                    uebernommen += gespeichert;
                    eingang.copyMessages(new Message[]{m}, gespeichert > 0 ? importiert : nichtUebernommen);
                    m.setFlag(Flags.Flag.DELETED, true);
                    LOG.info("Mail-Abholung: „{}“ von {} – {} Anhang/Anhänge übernommen", betreff(m), absender(m), gespeichert);
                }
            } finally {
                eingang.close(true); // verschobene Mails aus dem Eingangsordner entfernen
            }
        }
        return uebernommen;
    }

    record Anhang(String name, byte[] inhalt) {
    }

    private static Folder unterordner(Folder eltern, String name) throws MessagingException {
        Folder f = eltern.getFolder(name);
        if (!f.exists()) f.create(Folder.HOLDS_MESSAGES);
        return f;
    }

    private static void sammeln(Part teil, List<Anhang> anhaenge) throws MessagingException, IOException {
        if (teil.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) teil.getContent();
            for (int i = 0; i < mp.getCount(); i++) sammeln(mp.getBodyPart(i), anhaenge);
            return;
        }
        if (teil.isMimeType("message/rfc822")) { // weitergeleitete Mail als Anhang
            sammeln((Part) teil.getContent(), anhaenge);
            return;
        }
        String name = dateiname(teil);
        byte[] inhalt = teil.getInputStream().readAllBytes();
        if (uebernehmen(name, teil.getContentType(), teil.getDisposition(), inhalt.length)) {
            anhaenge.add(new Anhang(name == null ? "anhang.pdf" : name, inhalt));
        }
    }

    /** Welche Teile einer Mail Dokumente sind: PDFs immer, Bilder nur als echte (nicht eingebettete) Anhänge ab 30 KB. */
    static boolean uebernehmen(String name, String contentType, String disposition, long bytes) {
        String typ = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (typ.startsWith("application/pdf") || n.endsWith(".pdf")) return bytes > 0;
        if (n.matches(".*\\.(xlsx|xlsm|xls|ods|csv|docx|doc|odt)$")) return bytes > 0; // Büro-Dateien (Excel, Word …)
        boolean bild = typ.startsWith("image/") || n.matches(".*\\.(jpe?g|png|heic|tiff?)$");
        boolean eingebettet = disposition != null && disposition.equalsIgnoreCase(Part.INLINE) || name == null;
        return bild && !eingebettet && bytes >= MIN_BILD_BYTES;
    }

    private static String dateiname(Part teil) throws MessagingException {
        String name = teil.getFileName();
        if (name == null) return null;
        try {
            return MimeUtility.decodeText(name);
        } catch (UnsupportedEncodingException e) {
            return name;
        }
    }

    private static String betreff(Message m) {
        try {
            return m.getSubject();
        } catch (MessagingException e) {
            return "?";
        }
    }

    private static String absender(Message m) {
        try {
            Address[] von = m.getFrom();
            if (von == null || von.length == 0) return "?";
            return von[0] instanceof jakarta.mail.internet.InternetAddress ia ? ia.toUnicodeString() : von[0].toString();
        } catch (MessagingException e) {
            return "?";
        }
    }
}
