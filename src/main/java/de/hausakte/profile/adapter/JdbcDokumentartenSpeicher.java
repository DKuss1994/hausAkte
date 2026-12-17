package de.hausakte.profile.adapter;

import de.hausakte.profile.application.DokumentartenSpeicher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
class JdbcDokumentartenSpeicher implements DokumentartenSpeicher {

    private final JdbcClient jdbc;

    JdbcDokumentartenSpeicher(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> laden() {
        return jdbc.sql("select yaml from dokumentarten where id = 1").query(String.class).optional();
    }

    @Override
    public void speichern(String yaml) {
        jdbc.sql("""
                insert into dokumentarten (id, yaml) values (1, :yaml)
                on conflict (id) do update set yaml = excluded.yaml, geaendert_am = now()""").param("yaml", yaml).update();
    }
}
