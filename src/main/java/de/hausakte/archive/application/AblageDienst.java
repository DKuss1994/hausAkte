package de.hausakte.archive.application;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.DokumentDetail;
import de.hausakte.archive.DokumentId;
import de.hausakte.archive.DokumentKurz;
import de.hausakte.archive.NeuesDokument;
import de.hausakte.archive.NeuverarbeitungAngefordert;
import de.hausakte.archive.OriginalDatei;
import de.hausakte.archive.PersonZuordnung;
import de.hausakte.identity.PersonId;
import de.hausakte.archive.VerarbeitungsErgebnis;
import de.hausakte.archive.VerarbeitungsStand;
import de.hausakte.archive.domain.Dokument;
import de.hausakte.archive.domain.Original;
import de.hausakte.archive.domain.Verarbeitung;
import de.hausakte.shared.Pruefsumme;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

public class AblageDienst implements Ablage, VerarbeitungsStand, PersonZuordnung, de.hausakte.archive.Erkennungsstand {

    private final DokumentRepository repository;
    private final Ereignisse ereignisse;
    private final Dateiablage dateien;

    public AblageDienst(DokumentRepository repository, Ereignisse ereignisse, Dateiablage dateien) {
        this.repository = repository;
        this.ereignisse = ereignisse;
        this.dateien = dateien;
    }

    /** Löscht das Dokument mit allen Dateien (Originale, PDF, Vorschau, Seitenbilder). */
    public void loeschen(DokumentId id) {
        Dokument d = repository.finde(id).orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
        var pfade = new java.util.ArrayList<String>();
        d.originale().forEach(o -> pfade.add(o.pfad()));
        if (d.verarbeitung().pdfPfad() != null) pfade.add(d.verarbeitung().pdfPfad());
        if (d.verarbeitung().vorschauPfad() != null) pfade.add(d.verarbeitung().vorschauPfad());
        pfade.add("seiten/" + id);
        repository.loeschen(id);
        dateien.loeschen(pfade);
    }

    /**
     * Weitere Dokumente werden zu Folgeseiten des ersten; abgeleitete Dateien der weiteren fallen weg, Originale bleiben.
     * Wurde eines schon mit einem anderen zusammengeführt, zählt das Dokument, in dem es jetzt steckt.
     */
    public void zusammenfuehren(List<DokumentId> angefragt) {
        var ids = new java.util.ArrayList<DokumentId>();
        for (DokumentId id : angefragt) {
            DokumentId aktuell = repository.aktuellesDokument(id)
                    .orElseThrow(() -> new IllegalStateException("Ein Foto gibt es nicht mehr (gelöscht?) – Zusammenführen nicht möglich."));
            if (!ids.contains(aktuell)) ids.add(aktuell);
        }
        if (ids.size() < 2) return;
        Dokument haupt = repository.finde(ids.getFirst()).orElseThrow();
        var seiten = new java.util.ArrayList<de.hausakte.archive.domain.Original>();
        var abgeleitet = new java.util.ArrayList<String>();
        for (DokumentId weiteres : ids.subList(1, ids.size())) {
            Dokument d = repository.finde(weiteres).orElseThrow();
            seiten.addAll(d.originale());
            if (d.verarbeitung().pdfPfad() != null) abgeleitet.add(d.verarbeitung().pdfPfad());
            if (d.verarbeitung().vorschauPfad() != null) abgeleitet.add(d.verarbeitung().vorschauPfad());
            abgeleitet.add("seiten/" + weiteres);
            repository.loeschen(weiteres);
        }
        repository.speichern(haupt.anhaengen(seiten));
        dateien.loeschen(abgeleitet);
        ereignisse.veroeffentlichen(new NeuverarbeitungAngefordert(haupt.id()));
    }

    public List<DokumentKurz> imOrdner(de.hausakte.archive.OrdnerId ordner) {
        return kurz(repository.imOrdner(ordner));
    }

    public List<DokumentKurz> ohneOrdner() {
        return kurz(repository.ohneOrdner());
    }

    public List<DokumentKurz> kannWeg() {
        return kurz(repository.kannWeg());
    }

    public void umbenennen(DokumentId id, String titel) {
        aendern(id, d -> d.umbenennen(titel));
    }

    private List<DokumentKurz> kurz(List<Dokument> liste) {
        return liste.stream().map(d -> new DokumentKurz(d.id(), d.titel(), d.status().anzeige(), d.erfasstAm(), d.erfasstVon(),
                d.personen(), d.verarbeitung().vorschauPfad())).toList();
    }

    @Override
    public void anlegen(NeuesDokument neu) {
        var originale = neu.originale().stream()
                .map(o -> new Original(o.nr(), o.dateiname(), o.format(), o.groesse(), o.pruefsumme(), o.pfad()))
                .toList();
        repository.speichern(Dokument.erfasst(neu.id(), neu.titel(), neu.personen(), neu.erfasstAm(), neu.erfasstVon(),
                originale));
        if (neu.stapel() != null) repository.stapelSetzen(neu.id(), neu.stapel(), neu.position());
    }

    @Override
    public Optional<DokumentId> findeNachPruefsumme(Pruefsumme pruefsumme) {
        return repository.findeNachPruefsumme(pruefsumme);
    }

    @Override
    public List<DokumentKurz> neueste(int anzahl) {
        return repository.neueste(anzahl).stream()
                .map(d -> new DokumentKurz(d.id(), d.titel(), d.status().anzeige(), d.erfasstAm(), d.erfasstVon(),
                        d.personen(), d.verarbeitung().vorschauPfad()))
                .toList();
    }

    @Override
    public Optional<DokumentDetail> finde(DokumentId id) {
        return repository.finde(id).map(d -> {
            Verarbeitung v = d.verarbeitung();
            return new DokumentDetail(d.id(), d.titel(), d.status().anzeige(), d.erfasstAm(), d.erfasstVon(),
                    d.personen(), d.originale().stream()
                    .map(o -> new OriginalDatei(o.nr(), o.dateiname(), o.format(), o.groesse(), o.pruefsumme(), o.pfad()))
                    .toList(), v.text(), v.pdfPfad(), v.vorschauPfad(), v.warnungen(), v.konfidenz(), v.fehlergrund(),
                    d.art(), d.ordner(), d.kannWeg());
        });
    }

    @Override
    public void verarbeitungBegonnen(DokumentId id) {
        aendern(id, Dokument::verarbeitungBeginnen);
    }

    @Override
    public void verarbeitungAbgeschlossen(DokumentId id, VerarbeitungsErgebnis e) {
        aendern(id, d -> d.verarbeitungAbschliessen(
                new Verarbeitung(e.text(), e.pdfPfad(), e.vorschauPfad(), e.warnungen(), e.konfidenz(), null)));
    }

    @Override
    public void verarbeitungFehlgeschlagen(DokumentId id, String grund) {
        aendern(id, d -> d.verarbeitungFehlgeschlagen(grund));
    }

    @Override
    public void erkannt(DokumentId id, String status) {
        aendern(id, d -> d.erkennungAbschliessen(de.hausakte.archive.domain.Status.valueOf(status)));
    }

    @Override
    public void personVorschlagen(DokumentId id, PersonId person) {
        aendern(id, d -> d.personVorschlagen(person));
    }

    /** Aus der Oberfläche: Dokument erneut durch die Verarbeitung schicken. */
    public void neuVerarbeiten(DokumentId id) {
        aendern(id, Dokument::neuVerarbeiten);
        ereignisse.veroeffentlichen(new NeuverarbeitungAngefordert(id));
    }

    private void aendern(DokumentId id, UnaryOperator<Dokument> aenderung) {
        Dokument d = repository.finde(id).orElseThrow(() -> new IllegalStateException("Dokument " + id + " gibt es nicht."));
        repository.speichern(aenderung.apply(d));
    }
}
