package de.hausakte.fristen.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.fristen.Fristenuebersicht;
import de.hausakte.fristen.application.FristRepository;
import de.hausakte.fristen.application.FristenErkennen;
import de.hausakte.fristen.domain.Frist;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.OcrAbgeschlossen;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;

import java.time.LocalDate;
import java.time.ZoneId;

@Configuration
class FristenKonfiguration {

    @Bean
    FristenErkennen fristenErkennen(Ablage ablage, FristRepository fristen) {
        return new FristenErkennen(ablage::finde, fristen);
    }

    @Bean
    Fristenuebersicht fristenuebersicht(FristRepository fristen) {
        return anzahl -> {
            LocalDate heute = LocalDate.now(ZoneId.of("Europe/Berlin"));
            return fristen.alle().stream().filter(f -> !f.erledigt()).limit(anzahl).map(f -> {
                var d = Frist.dringlichkeit(f.frist().datum(), heute);
                return new Fristenuebersicht.Naechste(f.dokument().toString(), f.titel(), f.frist().datum(), f.frist().art().anzeige(),
                        d == Frist.Dringlichkeit.UEBERFAELLIG, d == Frist.Dringlichkeit.BALD);
            }).toList();
        };
    }

    @Bean
    Ausloeser fristenAusloeser(Warteschlange warteschlange) {
        return new Ausloeser(warteschlange);
    }

    static class Ausloeser {
        private final Warteschlange warteschlange;

        Ausloeser(Warteschlange warteschlange) {
            this.warteschlange = warteschlange;
        }

        @ApplicationModuleListener
        void nachOcr(OcrAbgeschlossen e) {
            warteschlange.einreihen(FristenErkennen.SCHRITT, e.dokument().wert(), Prioritaet.NEU);
        }
    }
}
