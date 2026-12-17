package de.hausakte.identity.adapter.jdbc;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.application.BenutzerRepository;
import de.hausakte.identity.domain.Benutzer;
import de.hausakte.identity.domain.BenutzerId;
import de.hausakte.identity.domain.Login;
import de.hausakte.identity.domain.Rolle;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcBenutzerRepository implements BenutzerRepository {

    private static final RowMapper<Benutzer> ZEILE = (rs, i) -> {
        UUID person = rs.getObject("person_id", UUID.class);
        return new Benutzer(new BenutzerId(rs.getObject("id", UUID.class)), new Login(rs.getString("login")),
                rs.getString("passwort_hash"), Rolle.valueOf(rs.getString("rolle")),
                person == null ? null : new PersonId(person));
    };

    private final JdbcClient jdbc;

    JdbcBenutzerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void speichern(Benutzer benutzer) {
        jdbc.sql("""
                        insert into benutzer (id, login, passwort_hash, rolle, person_id)
                        values (:id, :login, :hash, :rolle, :person)
                        on conflict (id) do update set login = excluded.login, passwort_hash = excluded.passwort_hash,
                            rolle = excluded.rolle, person_id = excluded.person_id""")
                .param("id", benutzer.id().wert())
                .param("login", benutzer.login().wert())
                .param("hash", benutzer.passwortHash())
                .param("rolle", benutzer.rolle().name())
                .param("person", benutzer.person() == null ? null : benutzer.person().wert())
                .update();
    }

    @Override
    public Optional<Benutzer> findeNachLogin(Login login) {
        return jdbc.sql("select * from benutzer where login = :login").param("login", login.wert()).query(ZEILE).optional();
    }

    @Override
    public List<Benutzer> alle() {
        return jdbc.sql("select * from benutzer").query(ZEILE).list();
    }

    @Override
    public long anzahl() {
        return jdbc.sql("select count(*) from benutzer").query(Long.class).single();
    }
}
