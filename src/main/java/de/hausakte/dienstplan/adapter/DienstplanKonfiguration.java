package de.hausakte.dienstplan.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.PersonZuordnung;
import de.hausakte.dienstplan.application.DienstplanAuswertung;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.dienstplan.domain.Dienstnamen;
import de.hausakte.dienstplan.domain.KopfLeser;
import de.hausakte.identity.Personen;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.OcrAbgeschlossen;
import de.hausakte.processing.OcrSeiten;
import de.hausakte.processing.Zellenleser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;

import java.util.Arrays;

@Configuration
class DienstplanKonfiguration {

    @Bean
    Dienstnamen dienstnamen(@Value("${hausakte.dienstplan.bekannte-namen:}") String namen) {
        return new Dienstnamen(Arrays.stream(namen.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList());
    }

    @Bean
    DienstplanAuswertung dienstplanAuswertung(Ablage ablage, OcrSeiten ocr, Zellenleser zellenleser, DienstplanRepository plaene,
                                              Personen personen, PersonZuordnung zuordnung, Dienstnamen namen) {
        return new DienstplanAuswertung(ablage::finde, ocr, zellenleser, plaene, personen::alle, zuordnung, namen);
    }

    /** Nach der OCR: Ist es eine „Dienstplanauskunft“, wird der Plan automatisch ausgewertet. */
    @Bean
    Erkennung dienstplanErkennung(Ablage ablage, Warteschlange warteschlange) {
        return new Erkennung(ablage, warteschlange);
    }

    static class Erkennung {
        private final Ablage ablage;
        private final Warteschlange warteschlange;

        Erkennung(Ablage ablage, Warteschlange warteschlange) {
            this.ablage = ablage;
            this.warteschlange = warteschlange;
        }

        @ApplicationModuleListener
        void nachOcr(OcrAbgeschlossen ereignis) {
            ablage.finde(ereignis.dokument())
                    .filter(d -> KopfLeser.istDienstplan(d.text()))
                    .ifPresent(d -> warteschlange.einreihen(DienstplanAuswertung.SCHRITT, d.id().wert(), Prioritaet.NEU));
        }
    }
}
