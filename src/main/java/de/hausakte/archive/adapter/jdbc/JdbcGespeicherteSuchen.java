package de.hausakte.archive.adapter.jdbc;

import de.hausakte.archive.application.GespeicherteSuchen;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
class JdbcGespeicherteSuchen implements GespeicherteSuchen {

    private final JdbcClient jdbc;

    JdbcGespeicherteSuchen(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void speichern(String name, String abfrage) {
        jdbc.sql("""
                        insert into gespeicherte_suche (id, name, abfrage) values (:id, :name, :abfrage)
                        on conflict (name) do update set abfrage = excluded.abfrage""")
                .param("id", UUID.randomUUID()).param("name", name).param("abfrage", abfrage).update();
    }

    @Override
    public void loeschen(UUID id) {
        jdbc.sql("delete from gespeicherte_suche where id = :id").param("id", id).update();
    }

    @Override
    public List<Gespeichert> alle() {
        return jdbc.sql("select id, name, abfrage from gespeicherte_suche order by lower(name)")
                .query((rs, i) -> new Gespeichert(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3))).list();
    }
}
