package de.hausakte.gehalt.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.gehalt.application.GehaltRepository;
import de.hausakte.gehalt.domain.Abrechnung;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcGehaltRepository implements GehaltRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcGehaltRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void speichern(DokumentId dokument, Abrechnung a) {
        jdbc.sql("""
                        insert into gehaltsabrechnung (dokument_id, monat, sicher, daten) values (:id, :monat, :sicher, cast(:daten as jsonb))
                        on conflict (dokument_id) do update set monat = excluded.monat, sicher = excluded.sicher,
                            daten = excluded.daten, ausgewertet_am = now()""")
                .param("id", dokument.wert()).param("monat", a.monat() == null ? null : Date.valueOf(a.monat().atDay(1)))
                .param("sicher", a.istSicher()).param("daten", json.writeValueAsString(a)).update();
    }

    @Override
    public Optional<Abrechnung> finde(DokumentId dokument) {
        return jdbc.sql("select daten from gehaltsabrechnung where dokument_id = :id").param("id", dokument.wert())
                .query((rs, i) -> json.readValue(rs.getString(1), Abrechnung.class)).optional();
    }

    @Override
    public List<Eintrag> alle() {
        return jdbc.sql("select dokument_id, daten from gehaltsabrechnung order by monat desc nulls last")
                .query((rs, i) -> new Eintrag(new DokumentId(rs.getObject(1, UUID.class)), json.readValue(rs.getString(2), Abrechnung.class)))
                .list();
    }

    @Override
    public Optional<de.hausakte.gehalt.domain.Korrektur> korrektur(DokumentId dokument) {
        return jdbc.sql("select korrektur from gehaltsabrechnung where dokument_id = :id and korrektur is not null")
                .param("id", dokument.wert())
                .query((rs, i) -> json.readValue(rs.getString(1), de.hausakte.gehalt.domain.Korrektur.class)).optional();
    }

    @Override
    public void korrekturSpeichern(DokumentId dokument, de.hausakte.gehalt.domain.Korrektur korrektur) {
        jdbc.sql("update gehaltsabrechnung set korrektur = cast(:k as jsonb) where dokument_id = :id")
                .param("k", korrektur == null ? null : json.writeValueAsString(korrektur)).param("id", dokument.wert()).update();
    }
}
