package de.hausakte.archive.application;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.domain.Dokument;
import de.hausakte.shared.Pruefsumme;

import java.util.List;
import java.util.Optional;

public interface DokumentRepository {
    void speichern(Dokument dokument);

    Optional<Dokument> finde(DokumentId id);

    Optional<DokumentId> findeNachPruefsumme(Pruefsumme pruefsumme);

    List<Dokument> neueste(int anzahl);

    List<Dokument> imOrdner(de.hausakte.archive.OrdnerId ordner);

    List<Dokument> ohneOrdner();

    List<Dokument> kannWeg();

    java.util.Map<de.hausakte.archive.OrdnerId, Integer> anzahlJeOrdner();

    void loeschen(DokumentId id);

    /** Das Dokument selbst oder – wurde es mit einem anderen zusammengeführt – das, in dem seine Seiten jetzt stecken. */
    Optional<DokumentId> aktuellesDokument(DokumentId id);

    void datumSetzen(DokumentId id, java.time.LocalDate datum);

    void stapelSetzen(DokumentId id, java.util.UUID stapel, int position);

    java.util.Optional<java.util.UUID> stapelVon(DokumentId id);

    List<DokumentId> imStapel(java.util.UUID stapel);

    boolean stapelVerarbeitet(java.util.UUID stapel);

    void stapelAbschliessen(java.util.UUID stapel);
}
