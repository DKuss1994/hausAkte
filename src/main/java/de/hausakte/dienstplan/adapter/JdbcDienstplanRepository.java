package de.hausakte.dienstplan.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.dienstplan.domain.Dienstplan;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Der Dienstplan ist ein Aggregat und wird als Ganzes (JSON) gespeichert; Zeitraum und Status als Spalten für Listen. */
@Repository
class JdbcDienstplanRepository implements DienstplanRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcDienstplanRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void speichern(DokumentId dokument, Dienstplan plan) {
        jdbc.sql("""
                        insert into dienstplan (dokument_id, von, bis, sicher, daten, ausgewertet_am)
                        values (:id, :von, :bis, :sicher, cast(:daten as jsonb), now())
                        on conflict (dokument_id) do update set von = excluded.von, bis = excluded.bis,
                            sicher = excluded.sicher, daten = excluded.daten, ausgewertet_am = now()""")
                .param("id", dokument.wert())
                .param("von", plan.von() == null ? null : Date.valueOf(plan.von()))
                .param("bis", plan.bis() == null ? null : Date.valueOf(plan.bis()))
                .param("sicher", plan.istSicher())
                .param("daten", json.writeValueAsString(plan))
                .update();
    }

    @Override
    public Optional<Dienstplan> finde(DokumentId dokument) {
        return jdbc.sql("select daten from dienstplan where dokument_id = :id").param("id", dokument.wert())
                .query((rs, i) -> json.readValue(rs.getString(1), Dienstplan.class)).optional();
    }

    @Override
    public List<Eintrag> alle() {
        return jdbc.sql("select dokument_id, von, bis, sicher from dienstplan order by von desc nulls last")
                .query((rs, i) -> new Eintrag(new DokumentId(rs.getObject(1, UUID.class)),
                        rs.getDate(2) == null ? null : rs.getDate(2).toLocalDate(),
                        rs.getDate(3) == null ? null : rs.getDate(3).toLocalDate(), rs.getBoolean(4)))
                .list();
    }
}
