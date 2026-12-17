package de.hausakte.classification.adapter;

import de.hausakte.archive.Ablage;
import de.hausakte.archive.Einsortierung;
import de.hausakte.archive.Erkennungsstand;
import de.hausakte.archive.VonHandEingeordnet;
import de.hausakte.classification.application.DokumentErkennen;
import de.hausakte.classification.application.StapelPruefen;
import de.hausakte.archive.Stapelablage;
import de.hausakte.classification.application.ErkennungsPorts;
import de.hausakte.identity.Personen;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.processing.OcrAbgeschlossen;
import de.hausakte.profile.Dokumentartenkatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.ApplicationModuleListener;

@Configuration
class ErkennungsKonfiguration {

    @Bean
    DokumentErkennen dokumentErkennen(Ablage ablage, Dokumentartenkatalog arten, Personen personen, Einsortierung einsortierung,
                                      Erkennungsstand stand, JdbcErkennungsSpeicher speicher, tools.jackson.databind.json.JsonMapper json,
                                      Warteschlange warteschlange,
                                      @org.springframework.beans.factory.annotation.Value("${hausakte.llm.aktiv:true}") boolean llmAktiv,
                                      @org.springframework.beans.factory.annotation.Value("${hausakte.llm.url:http://host.docker.internal:11435}") String llmUrl,
                                      @org.springframework.beans.factory.annotation.Value("${hausakte.llm.modell:qwen2.5:7b-instruct}") String modell) {
        var sprachmodell = llmAktiv
                ? new OllamaSprachmodell(java.net.URI.create(llmUrl), modell, json, java.time.Duration.ofMinutes(10)) : null;
        return new DokumentErkennen(new ErkennungsPorts(ablage::finde, arten::alle, personen::alle, einsortierung, stand::erkannt,
                speicher, speicher, sprachmodell,
                id -> warteschlange.einreihen(DokumentErkennen.SCHRITT, id.wert(), Prioritaet.NACHVERARBEITUNG)));
    }

    @Bean
    de.hausakte.classification.application.ZusammenfassungErstellen zusammenfassungErstellen(Ablage ablage,
            org.springframework.jdbc.core.simple.JdbcClient jdbc, tools.jackson.databind.json.JsonMapper json,
            @org.springframework.beans.factory.annotation.Value("${hausakte.llm.aktiv:true}") boolean llmAktiv,
            @org.springframework.beans.factory.annotation.Value("${hausakte.llm.url:http://host.docker.internal:11435}") String llmUrl,
            @org.springframework.beans.factory.annotation.Value("${hausakte.llm.modell:qwen2.5:7b-instruct}") String modell) {
        var sprachmodell = llmAktiv
                ? new OllamaSprachmodell(java.net.URI.create(llmUrl), modell, json, java.time.Duration.ofMinutes(10)) : null;
        return new de.hausakte.classification.application.ZusammenfassungErstellen(ablage::finde, sprachmodell,
                (id, z) -> ZusammenfassungController.speichern(jdbc, id.wert(), z));
    }

    @Bean
    StapelPruefen stapelPruefen(Stapelablage stapel, Ablage ablage, Dokumentartenkatalog arten, Warteschlange warteschlange,
                                JdbcErkennungsSpeicher speicher) {
        return new StapelPruefen(stapel, ablage::finde, arten::alle, warteschlange, speicher);
    }

    @Bean
    Ausloeser erkennungsAusloeser(Warteschlange warteschlange, DokumentErkennen erkennen, Stapelablage stapel) {
        return new Ausloeser(warteschlange, erkennen, stapel);
    }

    static class Ausloeser {
        private final Warteschlange warteschlange;
        private final DokumentErkennen erkennen;
        private final Stapelablage stapel;

        Ausloeser(Warteschlange warteschlange, DokumentErkennen erkennen, Stapelablage stapel) {
            this.warteschlange = warteschlange;
            this.erkennen = erkennen;
            this.stapel = stapel;
        }

        /** Einzelnes Foto: gleich erkennen. Foto aus einem Stapel: warten, bis alle gelesen sind, dann den Stapel prüfen. */
        @ApplicationModuleListener
        void nachOcr(OcrAbgeschlossen e) {
            warteschlange.einreihen(de.hausakte.classification.application.ZusammenfassungErstellen.SCHRITT, e.dokument().wert(),
                    de.hausakte.jobs.Prioritaet.NACHVERARBEITUNG);
            var s = stapel.stapelVon(e.dokument());
            if (s.isEmpty()) {
                warteschlange.einreihen(DokumentErkennen.SCHRITT, e.dokument().wert(), Prioritaet.NEU);
            } else if (stapel.stapelVerarbeitet(s.get())) {
                warteschlange.einreihen(StapelPruefen.SCHRITT, s.get(), Prioritaet.NEU);
            }
        }

        @ApplicationModuleListener
        void vonHand(VonHandEingeordnet e) {
            erkennen.vonHandEingeordnet(e.dokument(), e.art(), e.person());
        }
    }
}
