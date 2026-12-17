package de.hausakte.dienstplan.adapter;

import de.hausakte.IntegrationsTest;
import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.jobs.application.Abarbeitung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ende-zu-Ende: gezeichneter Dienstplan → OCR → Erkennung → Auswertung → Prüfansicht → CSV und .ics. */
class DienstplanIT extends IntegrationsTest {

    @Autowired MockMvc mvc;
    @Autowired Ablage ablage;
    @Autowired Abarbeitung abarbeitung;
    @Autowired DienstplanRepository plaene;
    @Autowired JdbcClient jdbc;

    /** Dezember 2026 im Layout der echten Dienstplanauskunft (einzeilig), 3 Dienste + 1 Urlaub. */
    static byte[] dienstplanbild() throws Exception {
        var bild = new BufferedImage(2480, 2500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, bild.getWidth(), bild.getHeight());
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 44));
        g.drawString("Dienstplanauskunft für Test, Daniel [999]", 150, 150);
        g.drawString("01.12.2026 - 31.12.2026", 1700, 150);
        g.drawString("Datum", 150, 230);
        g.drawString("Von - Bis", 450, 230);
        g.drawString("Std.", 830, 230);
        g.drawString("Auftrag / Dienst", 1000, 230);
        for (int t = 1; t <= 31; t++) {
            int y = 280 + t * 62;
            LocalDate d = LocalDate.of(2026, 12, t);
            g.drawString("%02d.12".formatted(t), 150, y);
            g.drawString(d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.GERMAN).substring(0, 2), 320, y);
            switch (t) {
                case 4 -> { g.drawString("19:00 - 06:30", 450, y); g.drawString("10:30", 830, y);
                            g.drawString("NORD Leitstelle \\ Nachtschicht 1", 1000, y); }
                case 8 -> { g.drawString("14:30 - 00:00", 450, y); g.drawString("09:00", 830, y);
                            g.drawString("NORD Leitstelle \\ Tagschicht 2 Spät", 1000, y); }
                case 19 -> { g.drawString("06:00 - 18:00", 450, y); g.drawString("11:15", 830, y);
                             g.drawString("NORD Leitstelle \\ Tagschicht 1 Wochenende", 1000, y); }
                case 21 -> { g.drawString("00:00 - 00:00", 450, y); g.drawString("Urlaub", 1000, y); }
                default -> { }
            }
        }
        g.drawString("Gesamtzeit: 30.45", 150, 2380);
        g.drawString("Arbeitstage: 3", 1200, 2380);
        g.dispose();
        var aus = new ByteArrayOutputStream();
        ImageIO.write(bild, "png", aus);
        return aus.toByteArray();
    }

    void warteBis(String sql, DokumentId id) throws InterruptedException {
        Instant ende = Instant.now().plus(Duration.ofSeconds(20));
        while (Instant.now().isBefore(ende)) {
            if (jdbc.sql(sql).param("id", id.wert()).query(Integer.class).single() > 0) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Zeitüberschreitung: " + sql);
    }

    @Test
    void hochgeladener_dienstplan_wird_erkannt_ausgewertet_und_exportiert() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung")
                        .file(new MockMultipartFile("datei", "Dienstplan.png", "image/png", dienstplanbild()))
                        .with(user("daniel")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        DokumentId id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));

        warteBis("select count(*) from job where dokument_id = :id and schritt = 'OCR'", id);
        while (abarbeitung.einenBearbeiten()) { }
        warteBis("select count(*) from job where dokument_id = :id and schritt = 'DIENSTPLAN'", id);
        while (abarbeitung.einenBearbeiten()) { }

        var plan = plaene.finde(id).orElseThrow();
        assertThat(plan.hinweise()).as("Hinweise").isEmpty();
        assertThat(plan.istSicher()).isTrue();
        assertThat(ablage.finde(id).orElseThrow().personen()).as("Person aus dem Kopf erkannt").hasSize(1);

        mvc.perform(get("/dienstplan/" + id).with(user("daniel")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dienstplan Dezember 2026")))
                .andExpect(content().string(containsString("Alles geprüft")));

        byte[] csv = mvc.perform(get("/dienstplan/" + id + "/csv").with(user("daniel")))
                .andExpect(header().string("Content-Disposition", containsString("Dienstplan-2026-12.csv")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8)).isEqualTo("""
                datum;wochentag;name;schicht;beginn;ende;pause_min;stunden;bemerkung\r
                04.12.2026;Fr;Daniel Test;Nachtschicht 1;19:00;06:30;60;10,50;NORD Leitstelle\r
                08.12.2026;Di;Daniel Test;Tagschicht 2 Spät;14:30;00:00;30;9,00;NORD Leitstelle\r
                19.12.2026;Sa;Daniel Test;Tagschicht 1 Wochenende;06:00;18:00;45;11,25;NORD Leitstelle\r
                21.12.2026;Mo;Daniel Test;Urlaub;;;;0,00;\r
                """);
        assertThat(DATEN.resolve("exports/Dienstplan-2026-12.csv")).exists();

        String ics = mvc.perform(get("/dienstplan/" + id + "/ics").with(user("daniel")))
                .andExpect(header().string("Content-Type", containsString("text/calendar")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(ics).contains("UID:20261204-daniel@hausakte", "SUMMARY:Nacht 19:00–06:30 (NORD Leitstelle)",
                "DTEND;TZID=Europe/Berlin:20261205T063000", "SUMMARY:Urlaub");

        mvc.perform(get("/dienstplan/" + id + "/zeile/2026-12-04.jpg").with(user("daniel")))
                .andExpect(header().string("Content-Type", "image/jpeg"));
    }

    @Test
    void korrektur_in_der_pruefansicht_wird_gespeichert() throws Exception {
        String antwort = mvc.perform(multipart("/api/erfassung")
                        .file(new MockMultipartFile("datei", "Plan2.png", "image/png", dienstplanbild()))
                        .param("erzwingen", "true").with(user("daniel")).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        DokumentId id = DokumentId.aus(antwort.replaceAll(".*\"dokumentId\":\"([^\"]+)\".*", "$1"));
        warteBis("select count(*) from job where dokument_id = :id and schritt = 'OCR'", id);
        while (abarbeitung.einenBearbeiten()) { }
        warteBis("select count(*) from job where dokument_id = :id and schritt = 'DIENSTPLAN'", id);
        while (abarbeitung.einenBearbeiten()) { }

        mvc.perform(post("/dienstplan/" + id).with(user("daniel")).with(csrf())
                        .param("dienst_2026-12-08", "Tagschicht 2 Spät").param("beginn_2026-12-08", "14:30")
                        .param("ende_2026-12-08", "23:00").param("stunden_2026-12-08", "8:00")
                        .param("bemerkung_2026-12-08", "früher Schluss"))
                .andExpect(status().is3xxRedirection());

        var zeile = plaene.finde(id).orElseThrow().zeile(LocalDate.of(2026, 12, 8));
        assertThat(zeile.korrigiert()).isTrue();
        assertThat(zeile.stundenMin()).isEqualTo(480);
        assertThat(zeile.bemerkung()).isEqualTo("früher Schluss");

        mvc.perform(post("/dienstplan/" + id).with(user("daniel")).with(csrf())
                        .param("dienst_2026-12-08", "Tagschicht 2 Spät").param("beginn_2026-12-08", "25:00")
                        .param("ende_2026-12-08", "23:00").param("stunden_2026-12-08", "8:00"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("fehler", containsString("Ungültige Uhrzeit")));
    }
}
