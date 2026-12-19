package de.hausakte.capture.application;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.DokumentKurz;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.capture.DokumentErfasst;
import de.hausakte.capture.domain.Speicherpfad;
import de.hausakte.capture.domain.ZipGrenzen;
import de.hausakte.identity.PersonId;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static de.hausakte.capture.application.ErfassungsErgebnis.Art.ABGELEHNT;
import static de.hausakte.capture.application.ErfassungsErgebnis.Art.DUBLETTE;
import static de.hausakte.capture.application.ErfassungsErgebnis.Art.GESPEICHERT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErfassungsDienstTest {

    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    static final byte[] JPG_2 = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 7, 7, 7};
    static final byte[] PDF = "%PDF-1.7 Inhalt".getBytes();

    // --- Fakes ---------------------------------------------------------------------------------------------------

    static class FakeSpeicher implements OriginalSpeicher {
        final Map<String, byte[]> zwischen = new HashMap<>();
        final Map<String, byte[]> dauerhaft = new HashMap<>();
        int zaehler;
        long grenze = Long.MAX_VALUE;

        @Override public Zwischenablage zwischenspeichern(InputStream inhalt, long maxBytes) {
            try {
                byte[] daten = inhalt.readAllBytes();
                if (daten.length > grenze) throw new DateiZuGross("Die Datei ist zu groß (mehr als 4 Bytes).");
                String ref = "z" + (++zaehler);
                zwischen.put(ref, daten);
                byte[] kopf = java.util.Arrays.copyOf(daten, Math.min(daten.length, 32));
                return new Zwischenablage(ref, Pruefsumme.von(daten), daten.length, kopf);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        @Override public InputStream oeffnen(Zwischenablage z) { return new ByteArrayInputStream(zwischen.get(z.referenz())); }
        @Override public void uebernehmen(Zwischenablage z, Speicherpfad ziel) { dauerhaft.put(ziel.relativ(), zwischen.remove(z.referenz())); }
        @Override public void verwerfen(Zwischenablage z) { zwischen.remove(z.referenz()); }
        @Override public void loeschen(Speicherpfad pfad) { dauerhaft.remove(pfad.relativ()); }
    }

    static class FakeAblage implements Ablage {
        final List<NeuesDokument> angelegt = new ArrayList<>();
        boolean scheitern;

        @Override public void anlegen(NeuesDokument dokument) {
            if (scheitern) throw new IllegalStateException("Datenbank weg");
            angelegt.add(dokument);
        }
        @Override public Optional<DokumentId> findeNachPruefsumme(Pruefsumme summe) {
            return angelegt.stream().filter(d -> d.originale().stream().anyMatch(o -> o.pruefsumme().equals(summe)))
                    .map(NeuesDokument::id).findFirst();
        }
        @Override public List<DokumentKurz> neueste(int anzahl) { return List.of(); }
        @Override public Optional<DokumentDetail> finde(DokumentId id) { return Optional.empty(); }
    }

    final FakeSpeicher speicher = new FakeSpeicher();
    final FakeAblage ablage = new FakeAblage();
    final List<Object> ereignisse = new ArrayList<>();
    final PersonId daniel = PersonId.neu();
    final Transaktion transaktion = new Transaktion() {
        @Override public <T> T ausfuehren(Supplier<T> arbeit) { return arbeit.get(); }
    };
    final ErfassungsDienst dienst = new ErfassungsDienst(speicher, ablage, ereignisse::add, transaktion,
            id -> id.equals(daniel), ZipGrenzen.STANDARD,
            Clock.fixed(Instant.parse("2026-12-15T08:00:00Z"), ZoneOffset.UTC));

    Eingang eingang(String name, byte[] inhalt) {
        return new Eingang(name, new ByteArrayInputStream(inhalt), Optional.empty(), false, "daniel");
    }

    // --- Tests ---------------------------------------------------------------------------------------------------

    @Test
    void speichert_original_und_legt_wartendes_dokument_an() {
        var ergebnis = dienst.erfasse(eingang("Dienstplan_Dezember.jpg", JPG));

        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.art()).isEqualTo(GESPEICHERT);
            assertThat(e.dokument()).isPresent();
        });
        var dokument = ablage.angelegt.getFirst();
        assertThat(dokument.titel()).isEqualTo("Dienstplan_Dezember");
        assertThat(dokument.erfasstVon()).isEqualTo("daniel");
        assertThat(dokument.originale()).singleElement().satisfies(o -> {
            assertThat(o.format()).isEqualTo(Dateiformat.JPG);
            assertThat(o.dateiname()).isEqualTo("Dienstplan_Dezember.jpg");
            assertThat(o.pfad()).startsWith("originals/2026/12/").endsWith("-1.jpg");
        });
        assertThat(speicher.dauerhaft.get(dokument.originale().getFirst().pfad())).isEqualTo(JPG);
    }

    @Test
    void meldet_dokument_erfasst_fuer_die_weitere_verarbeitung() {
        var ergebnis = dienst.erfasse(eingang("a.pdf", PDF));
        assertThat(ereignisse).containsExactly(new DokumentErfasst(ergebnis.getFirst().dokument().orElseThrow()));
    }

    @Test
    void vorbelegte_person_wird_uebernommen() {
        dienst.erfasse(new Eingang("a.jpg", new ByteArrayInputStream(JPG), Optional.of(daniel), false, "daniel"));
        assertThat(ablage.angelegt.getFirst().personen()).containsExactly(daniel);
    }

    @Test
    void ohne_vorbelegung_bleibt_die_person_offen() {
        dienst.erfasse(eingang("a.jpg", JPG));
        assertThat(ablage.angelegt.getFirst().personen()).isEmpty();
    }

    @Test
    void unbekannte_person_wird_abgelehnt() {
        assertThatThrownBy(() -> dienst.erfasse(new Eingang("a.jpg", new ByteArrayInputStream(JPG),
                Optional.of(PersonId.neu()), false, "daniel")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nicht_unterstuetztes_format_wird_abgelehnt_und_nicht_gespeichert() {
        var ergebnis = dienst.erfasse(eingang("notizen.jpg", "nur Text".getBytes()));

        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.art()).isEqualTo(ABGELEHNT);
            assertThat(e.meldung()).isEqualTo("Dieses Dateiformat wird nicht unterstützt. Erlaubt sind JPG, PNG, HEIC, PDF, ZIP sowie Excel, Word und CSV.");
        });
        assertThat(ablage.angelegt).isEmpty();
        assertThat(speicher.zwischen).isEmpty();
        assertThat(speicher.dauerhaft).isEmpty();
    }

    @Test
    void dublette_wird_gemeldet_statt_gespeichert() {
        var erstes = dienst.erfasse(eingang("a.jpg", JPG)).getFirst().dokument().orElseThrow();

        var ergebnis = dienst.erfasse(eingang("a-kopie.jpg", JPG));

        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.art()).isEqualTo(DUBLETTE);
            assertThat(e.vorhandenes()).contains(erstes);
            assertThat(e.meldung()).isEqualTo("Diese Datei ist schon gespeichert.");
        });
        assertThat(ablage.angelegt).hasSize(1);
        assertThat(speicher.zwischen).isEmpty();
    }

    @Test
    void dublette_kann_bewusst_trotzdem_gespeichert_werden() {
        dienst.erfasse(eingang("a.jpg", JPG));
        var ergebnis = dienst.erfasse(new Eingang("a.jpg", new ByteArrayInputStream(JPG), Optional.empty(), true, "daniel"));
        assertThat(ergebnis.getFirst().art()).isEqualTo(GESPEICHERT);
        assertThat(ablage.angelegt).hasSize(2);
    }

    @Test
    void zip_wird_in_einzelne_dokumente_zerlegt() throws IOException {
        var ergebnis = dienst.erfasse(eingang("scans.zip", zip(Map.of("eins.jpg", JPG, "zwei.pdf", PDF, "liesmich.txt", "Text".getBytes()))));

        assertThat(ergebnis).extracting(ErfassungsErgebnis::dateiname)
                .containsExactlyInAnyOrder("eins.jpg", "zwei.pdf", "liesmich.txt");
        assertThat(ergebnis).filteredOn(e -> e.art() == GESPEICHERT).hasSize(2);
        assertThat(ergebnis).filteredOn(e -> e.art() == ABGELEHNT).extracting(ErfassungsErgebnis::dateiname)
                .containsExactly("liesmich.txt");
        assertThat(speicher.zwischen).isEmpty();
    }

    @Test
    void zip_im_zip_wird_nicht_entpackt() throws IOException {
        var innen = zip(Map.of("a.jpg", JPG_2));
        var ergebnis = dienst.erfasse(eingang("aussen.zip", zip(Map.of("innen.zip", innen))));
        assertThat(ergebnis).singleElement().satisfies(e -> assertThat(e.art()).isEqualTo(ABGELEHNT));
    }

    @Test
    void zu_grosse_datei_wird_abgelehnt() {
        speicher.grenze = 4;
        var ergebnis = dienst.erfasse(eingang("riesig.pdf", PDF));
        assertThat(ergebnis).singleElement().satisfies(e -> {
            assertThat(e.art()).isEqualTo(ABGELEHNT);
            assertThat(e.meldung()).contains("zu groß");
        });
        assertThat(ablage.angelegt).isEmpty();
    }

    @Test
    void scheitert_die_datenbank_wird_die_datei_wieder_entfernt() {
        ablage.scheitern = true;
        assertThatThrownBy(() -> dienst.erfasse(eingang("a.jpg", JPG))).isInstanceOf(IllegalStateException.class);
        assertThat(speicher.dauerhaft).isEmpty();
        assertThat(ereignisse).isEmpty();
    }

    // --- Aufnahme mit der Kamera: mehrere Fotos = ein Dokument ----------------------------------------------------

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 5};

    Aufnahme aufnahme(byte[]... seiten) {
        var liste = new ArrayList<Aufnahme.Seite>();
        for (int i = 0; i < seiten.length; i++) {
            liste.add(new Aufnahme.Seite("seite-" + (i + 1) + ".jpg", new ByteArrayInputStream(seiten[i])));
        }
        return new Aufnahme(liste, Optional.empty(), false, "mia");
    }

    @Test
    void aufnahme_mit_mehreren_fotos_wird_ein_dokument_mit_seiten() {
        var ergebnis = dienst.erfasseAufnahme(aufnahme(JPG, JPG_2, PNG));

        assertThat(ergebnis.art()).isEqualTo(GESPEICHERT);
        assertThat(ablage.angelegt).singleElement().satisfies(d -> {
            assertThat(d.id()).isEqualTo(ergebnis.dokument().orElseThrow());
            assertThat(d.titel()).isEqualTo("Aufnahme 15.12.2026");
            assertThat(d.erfasstVon()).isEqualTo("mia");
            assertThat(d.stapel()).isNull();
            assertThat(d.originale()).extracting(o -> o.nr()).containsExactly(1, 2, 3);
            assertThat(d.originale()).extracting(o -> o.format()).containsExactly(Dateiformat.JPG, Dateiformat.JPG, Dateiformat.PNG);
            assertThat(d.originale().get(2).pfad()).endsWith("-3.png");
        });
        assertThat(speicher.dauerhaft).hasSize(3);
        assertThat(ereignisse).containsExactly(new DokumentErfasst(ergebnis.dokument().orElseThrow()));
    }

    @Test
    void aufnahme_uebernimmt_die_vorbelegte_person() {
        dienst.erfasseAufnahme(new Aufnahme(List.of(new Aufnahme.Seite("a.jpg", new ByteArrayInputStream(JPG))),
                Optional.of(daniel), false, "daniel"));
        assertThat(ablage.angelegt.getFirst().personen()).containsExactly(daniel);
    }

    @Test
    void aufnahme_nimmt_nur_fotos_an() {
        var ergebnis = dienst.erfasseAufnahme(aufnahme(JPG, PDF));

        assertThat(ergebnis.art()).isEqualTo(ABGELEHNT);
        assertThat(ergebnis.meldung()).isEqualTo("Seite 2 ist kein Foto. Erlaubt sind JPG, PNG und HEIC.");
        assertThat(ablage.angelegt).isEmpty();
        assertThat(speicher.zwischen).isEmpty();
        assertThat(speicher.dauerhaft).isEmpty();
    }

    @Test
    void zu_grosse_seite_lehnt_die_aufnahme_ab_und_raeumt_auf() {
        speicher.grenze = 8;
        var ergebnis = dienst.erfasseAufnahme(aufnahme(JPG, PNG));

        assertThat(ergebnis.art()).isEqualTo(ABGELEHNT);
        assertThat(ablage.angelegt).isEmpty();
        assertThat(speicher.zwischen).isEmpty();
    }

    @Test
    void schon_gespeichertes_foto_meldet_die_aufnahme_als_dublette() {
        var vorhanden = dienst.erfasse(eingang("alt.jpg", JPG_2)).getFirst().dokument().orElseThrow();

        var ergebnis = dienst.erfasseAufnahme(aufnahme(JPG, JPG_2));

        assertThat(ergebnis.art()).isEqualTo(DUBLETTE);
        assertThat(ergebnis.vorhandenes()).contains(vorhanden);
        assertThat(ablage.angelegt).hasSize(1);
        assertThat(speicher.zwischen).isEmpty();
    }

    @Test
    void dublette_in_der_aufnahme_kann_bewusst_gespeichert_werden() {
        dienst.erfasse(eingang("alt.jpg", JPG_2));
        var a = aufnahme(JPG, JPG_2);
        var ergebnis = dienst.erfasseAufnahme(new Aufnahme(a.seiten(), Optional.empty(), true, "mia"));
        assertThat(ergebnis.art()).isEqualTo(GESPEICHERT);
        assertThat(ablage.angelegt).hasSize(2);
    }

    @Test
    void leere_aufnahme_ist_ein_fehler() {
        assertThatThrownBy(() -> dienst.erfasseAufnahme(aufnahme())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fehler_beim_anlegen_der_aufnahme_hinterlaesst_keine_dateien() {
        ablage.scheitern = true;
        assertThatThrownBy(() -> dienst.erfasseAufnahme(aufnahme(JPG, JPG_2))).isInstanceOf(IllegalStateException.class);
        assertThat(speicher.dauerhaft).isEmpty();
        assertThat(speicher.zwischen).isEmpty();
    }

    static byte[] zip(Map<String, byte[]> dateien) throws IOException {
        var puffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(puffer)) {
            for (var e : dateien.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return puffer.toByteArray();
    }
}
