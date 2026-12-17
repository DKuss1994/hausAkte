package de.hausakte.jobs.adapter;

import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.application.JobRepository;
import de.hausakte.jobs.domain.Job;
import de.hausakte.jobs.domain.JobStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcJobRepository implements JobRepository {

    private static final RowMapper<Job> ZEILE = (rs, i) -> new Job(rs.getObject("id", UUID.class), rs.getString("schritt"),
            rs.getObject("dokument_id", UUID.class), rs.getInt("prioritaet"), JobStatus.valueOf(rs.getString("status")),
            rs.getInt("versuche"), rs.getObject("nicht_vor", OffsetDateTime.class).toInstant(), rs.getString("fehler"));

    private final JdbcClient jdbc;

    JdbcJobRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean einreihen(String schritt, UUID dokument, Prioritaet prioritaet, Instant jetzt) {
        Job job = Job.neu(schritt, dokument, prioritaet.wert(), jetzt);
        return jdbc.sql("""
                        insert into job (id, schritt, dokument_id, prioritaet, status, versuche, nicht_vor)
                        values (:id, :schritt, :dokument, :prioritaet, 'WARTET', 0, :nichtVor)
                        on conflict (schritt, dokument_id) where status in ('WARTET', 'LAEUFT') do nothing""")
                .param("id", job.id()).param("schritt", schritt).param("dokument", dokument)
                .param("prioritaet", job.prioritaet()).param("nichtVor", zeit(jetzt))
                .update() == 1;
    }

    @Override
    public Optional<Job> naechstenUebernehmen(Instant jetzt) {
        return jdbc.sql("""
                        update job set status = 'LAEUFT', versuche = versuche + 1
                        where id = (select id from job
                                    where status = 'WARTET' and nicht_vor <= :jetzt
                                    order by prioritaet desc, nicht_vor, erstellt_am
                                    limit 1 for update skip locked)
                        returning *""")
                .param("jetzt", zeit(jetzt))
                .query(ZEILE).optional();
    }

    @Override
    public void speichern(Job job) {
        jdbc.sql("""
                        update job set status = :status, versuche = :versuche, nicht_vor = :nichtVor, fehler = :fehler,
                                       prioritaet = :prioritaet
                        where id = :id""")
                .param("id", job.id()).param("status", job.status().name()).param("versuche", job.versuche())
                .param("nichtVor", zeit(job.nichtVor())).param("fehler", job.fehler())
                .param("prioritaet", job.prioritaet())
                .update();
    }

    @Override
    public int unterbrocheneZuruecksetzen() {
        return jdbc.sql("update job set status = 'WARTET' where status = 'LAEUFT'").update();
    }

    private static OffsetDateTime zeit(Instant zeitpunkt) {
        return OffsetDateTime.ofInstant(zeitpunkt, ZoneOffset.UTC);
    }
}
