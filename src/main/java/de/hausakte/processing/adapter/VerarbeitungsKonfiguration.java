package de.hausakte.processing.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.NeuverarbeitungAngefordert;
import de.hausakte.archive.VerarbeitungsStand;
import de.hausakte.capture.DokumentErfasst;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.application.DokumentVerarbeitung;
import de.hausakte.processing.Zellenleser;
import de.hausakte.processing.application.SeitenRepository;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;

@Configuration
class VerarbeitungsKonfiguration {

    @Bean
    Befehlsausfuehrer befehlsausfuehrer() {
        return new LokalerAusfuehrer();
    }

    @Bean
    JdbcSeitenRepository seitenRepository(JdbcClient jdbc, JsonMapper json) {
        return new JdbcSeitenRepository(jdbc, json);
    }

    @Bean
    DokumentVerarbeitung dokumentVerarbeitung(Ablage ablage, VerarbeitungsStand stand, Befehlsausfuehrer ausfuehrer,
                                              SeitenRepository seiten, ApplicationEventPublisher ereignisse,
                                              TransactionTemplate transaktion,
                                              @Value("${hausakte.daten.verzeichnis}") Path daten,
                                              @Value("${hausakte.ocr.seitenmodi:3,4,6}") List<Integer> seitenmodi) {
        return new DokumentVerarbeitung(ablage, stand, new OpenCvBildbearbeitung(), new TesseractTexterkennung(ausfuehrer),
                new PopplerPdfWerkzeug(ausfuehrer), new HeifConvertWandler(ausfuehrer),
                seiten,
                // Ereignisse in einer Transaktion veröffentlichen – nur dann werden sie gespeichert und zugestellt
                e -> transaktion.executeWithoutResult(s -> ereignisse.publishEvent(e)), daten.toAbsolutePath(), seitenmodi);
    }

    @Bean
    Zellenleser zellenleser(Befehlsausfuehrer ausfuehrer, @Value("${hausakte.daten.verzeichnis}") Path daten) {
        return new OpenCvZellenleser(daten.toAbsolutePath(), ausfuehrer);
    }

    /** Neue und neu angeforderte Dokumente landen in der Warteschlange (persistente Events, überstehen Neustarts). */
    @Bean
    Einreihung einreihung(Warteschlange warteschlange) {
        return new Einreihung(warteschlange);
    }

    static class Einreihung {
        private final Warteschlange warteschlange;

        Einreihung(Warteschlange warteschlange) {
            this.warteschlange = warteschlange;
        }

        @ApplicationModuleListener
        void beiErfassung(DokumentErfasst ereignis) {
            warteschlange.einreihen(DokumentVerarbeitung.SCHRITT, ereignis.dokument().wert(), Prioritaet.NEU);
        }

        @ApplicationModuleListener
        void beiNeuverarbeitung(NeuverarbeitungAngefordert ereignis) {
            warteschlange.einreihen(DokumentVerarbeitung.SCHRITT, ereignis.dokument().wert(), Prioritaet.NEU);
        }
    }
}
