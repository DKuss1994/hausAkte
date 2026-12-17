package de.hausakte.gehalt.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.gehalt.application.GehaltAuswertung;
import de.hausakte.gehalt.application.GehaltRepository;
import de.hausakte.gehalt.domain.Tarif;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.OcrAbgeschlossen;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;

@Configuration
class GehaltKonfiguration {

    @Bean
    GehaltAuswertung gehaltAuswertung(Ablage ablage, GehaltRepository repo) {
        return new GehaltAuswertung(ablage::finde, repo, Tarif.NRW_SICHERHEIT);
    }

    @Bean
    Ausloeser gehaltAusloeser(Ablage ablage, Warteschlange warteschlange) {
        return new Ausloeser(ablage, warteschlange);
    }

    static class Ausloeser {
        private final Ablage ablage;
        private final Warteschlange warteschlange;

        Ausloeser(Ablage ablage, Warteschlange warteschlange) {
            this.ablage = ablage;
            this.warteschlange = warteschlange;
        }

        @ApplicationModuleListener
        void nachOcr(OcrAbgeschlossen e) {
            ablage.finde(e.dokument()).filter(d -> GehaltAuswertung.istAbrechnung(d.text()))
                    .ifPresent(d -> warteschlange.einreihen(GehaltAuswertung.SCHRITT, d.id().wert(), Prioritaet.NEU));
        }
    }
}
