package de.hausakte.dubletten.adapter;

import de.hausakte.dubletten.application.DublettenPruefen;
import de.hausakte.dubletten.application.DublettenRepository;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.OcrAbgeschlossen;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;

@Configuration
class DublettenKonfiguration {

    @Bean
    DublettenPruefen dublettenPruefen(DublettenRepository repository) {
        return new DublettenPruefen(repository);
    }

    @Bean
    Ausloeser dublettenAusloeser(Warteschlange warteschlange) {
        return new Ausloeser(warteschlange);
    }

    static class Ausloeser {
        private final Warteschlange warteschlange;

        Ausloeser(Warteschlange warteschlange) {
            this.warteschlange = warteschlange;
        }

        @ApplicationModuleListener
        void nachOcr(OcrAbgeschlossen e) {
            warteschlange.einreihen(DublettenPruefen.SCHRITT, e.dokument().wert(), Prioritaet.NACHVERARBEITUNG);
        }
    }
}
