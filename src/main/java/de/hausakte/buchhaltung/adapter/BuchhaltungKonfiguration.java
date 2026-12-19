package de.hausakte.buchhaltung.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Einsortierung;
import de.hausakte.buchhaltung.application.Buchhaltung;
import de.hausakte.capture.Erfassung;
import de.hausakte.identity.PersonAnsicht;
import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

@Configuration
class BuchhaltungKonfiguration {

    static final String BENUTZER = "rechnung";
    static final String ART = "selbststaendigkeit";
    static final String ZIEL = "{person}/Selbstständigkeit/{jahr}";

    @Bean
    Buchhaltung buchhaltung(JdbcBuchhaltung speicher, RechnungPdf pdf, Erfassung erfassung, Einsortierung einsortierung,
                            Personen personen, Optional<Clock> uhr) {
        Buchhaltung.Archiv archiv = (dateiname, inhalt, inhaber) -> {
            Optional<PersonId> person = Optional.ofNullable(inhaber).map(PersonId::new);
            var id = erfassung.uebernehmen(dateiname, inhalt, person, BENUTZER);
            // gleich richtig einordnen – die Erkennung lässt bereits eingeordnete Dokumente in Ruhe
            id.ifPresent(d -> person.ifPresent(p -> einsortierung.einsortieren(new DokumentId(d), ART, ZIEL, Set.of(p), p,
                    personen.finde(p).map(PersonAnsicht::name).orElse(null), LocalDate.now(uhr.orElse(Clock.systemDefaultZone())))));
            return id;
        };
        return new Buchhaltung(speicher, pdf, archiv, uhr.orElse(Clock.systemDefaultZone()));
    }
}
