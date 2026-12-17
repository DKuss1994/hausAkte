package de.hausakte.identity.adapter.jdbc;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.application.PersonRepository;
import de.hausakte.identity.domain.Person;
import de.hausakte.identity.domain.PersonArt;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcPersonRepository implements PersonRepository {

    private static final RowMapper<Person> ZEILE = (rs, i) -> new Person(
            new PersonId(rs.getObject("id", UUID.class)), rs.getString("name"), PersonArt.valueOf(rs.getString("art")));

    private final JdbcClient jdbc;

    JdbcPersonRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void speichern(Person person) {
        jdbc.sql("""
                        insert into person (id, name, art) values (:id, :name, :art)
                        on conflict (id) do update set name = excluded.name, art = excluded.art""")
                .param("id", person.id().wert())
                .param("name", person.name())
                .param("art", person.art().name())
                .update();
    }

    @Override
    public Optional<Person> finde(PersonId id) {
        return jdbc.sql("select id, name, art from person where id = :id").param("id", id.wert()).query(ZEILE).optional();
    }

    @Override
    public Optional<Person> findeNachName(String name) {
        return jdbc.sql("select id, name, art from person where lower(name) = lower(:name)")
                .param("name", name).query(ZEILE).optional();
    }

    @Override
    public List<Person> alle() {
        return jdbc.sql("select id, name, art from person").query(ZEILE).list();
    }
}
