package de.hausakte.capture.application;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.capture.DokumentErfasst;
import de.hausakte.capture.domain.Speicherpfad;
import de.hausakte.capture.domain.ZipAbgelehnt;
import de.hausakte.capture.domain.ZipEntpacker;
import de.hausakte.capture.domain.ZipGrenzen;
import de.hausakte.shared.Dateiformat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Anwendungsfall „Datei erfassen“: prüfen, Dubletten erkennen, unverändert ablegen, Verarbeitung anstoßen. */
public class ErfassungsDienst {

    static final long MAX_DATEIGROESSE = 500L * 1024 * 1024;
    static final String NICHT_UNTERSTUETZT =
            "Dieses Dateiformat wird nicht unterstützt. Erlaubt sind JPG, PNG, HEIC, PDF, ZIP sowie Excel, Word und CSV.";

    private final OriginalSpeicher speicher;
    private final Ablage ablage;
    private final Ereignisse ereignisse;
    private final Transaktion transaktion;
    private final PersonPruefung personen;
    private final ZipEntpacker entpacker;
    private final Clock uhr;

    public ErfassungsDienst(OriginalSpeicher speicher, Ablage ablage, Ereignisse ereignisse, Transaktion transaktion,
                            PersonPruefung personen, ZipGrenzen zipGrenzen, Clock uhr) {
        this.speicher = speicher;
        this.ablage = ablage;
        this.ereignisse = ereignisse;
        this.transaktion = transaktion;
        this.personen = personen;
        this.entpacker = new ZipEntpacker(zipGrenzen);
        this.uhr = uhr;
    }

    public List<ErfassungsErgebnis> erfasse(Eingang eingang) {
        eingang.person().ifPresent(person -> {
            if (!personen.existiert(person)) {
                throw new IllegalArgumentException("Diese Person gibt es nicht.");
            }
        });
        Zwischenablage datei;
        try {
            datei = speicher.zwischenspeichern(eingang.inhalt(), MAX_DATEIGROESSE);
        } catch (DateiZuGross e) {
            return List.of(ErfassungsErgebnis.abgelehnt(eingang.dateiname(), e.getMessage()));
        }
        Dateiformat format = Dateiformat.erkenne(datei.kopf(), eingang.dateiname());
        if (format == Dateiformat.ZIP) {
            // Ein ZIP ist ein eigener Stapel (Reihenfolge wie im ZIP)
            var zipEingang = new Eingang(eingang.dateiname(), eingang.inhalt(), eingang.person(), eingang.erzwingen(),
                    eingang.benutzer(), eingang.stapel() != null ? eingang.stapel() : java.util.UUID.randomUUID(), eingang.position());
            return entpacke(zipEingang, datei);
        }
        return List.of(einzeln(eingang, eingang.dateiname(), datei, format, eingang.position()));
    }

    static final String NUR_FOTOS = "Seite %d ist kein Foto. Erlaubt sind JPG, PNG und HEIC.";
    private static final java.time.format.DateTimeFormatter TAG = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Kamera-Aufnahme: alle Fotos werden zusammen ein Dokument – oder gar nichts wird gespeichert. */
    public ErfassungsErgebnis erfasseAufnahme(Aufnahme aufnahme) {
        if (aufnahme.seiten().isEmpty()) throw new IllegalArgumentException("Die Aufnahme hat keine Seiten.");
        aufnahme.person().ifPresent(person -> {
            if (!personen.existiert(person)) throw new IllegalArgumentException("Diese Person gibt es nicht.");
        });
        Instant jetzt = uhr.instant();
        String titel = "Aufnahme " + TAG.format(jetzt.atZone(uhr.getZone()));
        var zwischen = new ArrayList<Zwischenablage>();
        try {
            int nr = 0;
            for (Aufnahme.Seite seite : aufnahme.seiten()) {
                nr++;
                Zwischenablage datei;
                try {
                    datei = speicher.zwischenspeichern(seite.inhalt(), MAX_DATEIGROESSE);
                } catch (DateiZuGross e) {
                    return ErfassungsErgebnis.abgelehnt(titel, "Seite " + nr + ": " + e.getMessage());
                }
                zwischen.add(datei);
                Dateiformat format = Dateiformat.erkenne(datei.kopf());
                if (format != Dateiformat.JPG && format != Dateiformat.PNG && format != Dateiformat.HEIC) {
                    return ErfassungsErgebnis.abgelehnt(titel, NUR_FOTOS.formatted(nr));
                }
                if (!aufnahme.erzwingen()) {
                    Optional<DokumentId> vorhanden = ablage.findeNachPruefsumme(datei.pruefsumme());
                    if (vorhanden.isPresent()) return ErfassungsErgebnis.dublette(titel, vorhanden.get());
                }
            }
            DokumentId id = DokumentId.neu();
            var originale = new ArrayList<OriginalDatei>();
            var pfade = new ArrayList<Speicherpfad>();
            for (int i = 0; i < zwischen.size(); i++) {
                Zwischenablage datei = zwischen.get(i);
                Dateiformat format = Dateiformat.erkenne(datei.kopf());
                Speicherpfad pfad = Speicherpfad.fuerOriginal(id, i + 1, format, jetzt);
                pfade.add(pfad);
                originale.add(new OriginalDatei(i + 1, aufnahme.seiten().get(i).dateiname(), format, datei.groesse(),
                        datei.pruefsumme(), pfad.relativ()));
            }
            var dokument = new NeuesDokument(id, titel, aufnahme.person().map(Set::of).orElse(Set.of()), jetzt,
                    aufnahme.benutzer(), originale, null, 0);
            try {
                transaktion.ausfuehren(() -> {
                    for (int i = 0; i < zwischen.size(); i++) speicher.uebernehmen(zwischen.get(i), pfade.get(i));
                    ablage.anlegen(dokument);
                    ereignisse.veroeffentlichen(new DokumentErfasst(id));
                    return id;
                });
            } catch (RuntimeException e) {
                pfade.forEach(speicher::loeschen);
                throw e;
            }
            zwischen.clear();
            return ErfassungsErgebnis.gespeichert(titel, id);
        } finally {
            zwischen.forEach(speicher::verwerfen);
        }
    }

    private List<ErfassungsErgebnis> entpacke(Eingang eingang, Zwischenablage zip) {
        var ergebnisse = new ArrayList<ErfassungsErgebnis>();
        try (InputStream inhalt = speicher.oeffnen(zip)) {
            entpacker.entpacke(inhalt, (name, eintrag) -> {
                Zwischenablage datei;
                try {
                    datei = speicher.zwischenspeichern(eintrag, MAX_DATEIGROESSE);
                } catch (DateiZuGross e) {
                    ergebnisse.add(ErfassungsErgebnis.abgelehnt(name, e.getMessage()));
                    return;
                }
                Dateiformat format = Dateiformat.erkenne(datei.kopf(), name);
                if (format == Dateiformat.ZIP) {
                    speicher.verwerfen(datei);
                    ergebnisse.add(ErfassungsErgebnis.abgelehnt(name, "Ein ZIP in einem ZIP wird nicht entpackt."));
                } else {
                    ergebnisse.add(einzeln(eingang, name, datei, format, eingang.position() * 1000 + ergebnisse.size()));
                }
            });
        } catch (ZipAbgelehnt e) {
            ergebnisse.add(ErfassungsErgebnis.abgelehnt(eingang.dateiname(), e.getMessage()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            speicher.verwerfen(zip);
        }
        return ergebnisse;
    }

    private ErfassungsErgebnis einzeln(Eingang eingang, String dateiname, Zwischenablage datei, Dateiformat format, int position) {
        if (!format.istUnterstuetzt()) {
            speicher.verwerfen(datei);
            return ErfassungsErgebnis.abgelehnt(dateiname, NICHT_UNTERSTUETZT);
        }
        if (!eingang.erzwingen()) {
            Optional<DokumentId> vorhanden = ablage.findeNachPruefsumme(datei.pruefsumme());
            if (vorhanden.isPresent()) {
                speicher.verwerfen(datei);
                return ErfassungsErgebnis.dublette(dateiname, vorhanden.get());
            }
        }
        DokumentId id = DokumentId.neu();
        Instant jetzt = uhr.instant();
        Speicherpfad pfad = Speicherpfad.fuerOriginal(id, 1, format, jetzt);
        var original = new OriginalDatei(1, dateiname, format, datei.groesse(), datei.pruefsumme(), pfad.relativ());
        var dokument = new NeuesDokument(id, titelAus(dateiname), eingang.person().map(Set::of).orElse(Set.of()), jetzt,
                eingang.benutzer(), List.of(original), eingang.stapel(), position);
        try {
            transaktion.ausfuehren(() -> {
                speicher.uebernehmen(datei, pfad);
                ablage.anlegen(dokument);
                ereignisse.veroeffentlichen(new DokumentErfasst(id));
                return id;
            });
        } catch (RuntimeException e) {
            speicher.loeschen(pfad);
            speicher.verwerfen(datei);
            throw e;
        }
        return ErfassungsErgebnis.gespeichert(dateiname, id);
    }

    static String titelAus(String dateiname) {
        int punkt = dateiname.lastIndexOf('.');
        return punkt > 0 ? dateiname.substring(0, punkt) : dateiname;
    }
}
