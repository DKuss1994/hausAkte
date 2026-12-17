package de.hausakte.jobs.adapter;

import de.hausakte.jobs.JobBearbeiter;
import de.hausakte.jobs.application.Abarbeitung;
import de.hausakte.jobs.application.JobRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.util.List;

@Configuration
@EnableScheduling
class JobsKonfiguration {

    @Bean
    @org.springframework.context.annotation.Primary
    de.hausakte.jobs.Warteschlange warteschlange(JobRepository jobs) {
        return new de.hausakte.jobs.application.Einreihen(jobs, Clock.systemUTC());
    }

    @Bean
    Abarbeitung abarbeitung(JobRepository jobs, List<JobBearbeiter> bearbeiter) {
        return new Abarbeitung(jobs, bearbeiter, Clock.systemUTC());
    }
}
