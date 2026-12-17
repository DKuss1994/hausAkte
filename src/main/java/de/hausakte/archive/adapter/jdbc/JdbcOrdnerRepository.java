package de.hausakte.archive.adapter.jdbc;

import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.application.OrdnerRepository;
import de.hausakte.archive.domain.Ordner;
import de.hausakte.identity.PersonId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Repository
class JdbcOrdnerRepository implements OrdnerRepository {

    private final JdbcClient jdbc;

    JdbcOrdnerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Ordner> alle() {
        return jdbc.sql("select id, elternteil, name, person_id from ordner").query((rs, i) -> new Ordner(
                new OrdnerId(rs.getObject(1, UUID.class)),
                rs.getObject(2, UUID.class) == null ? null : new OrdnerId(rs.getObject(2, UUID.class)),
                rs.getString(3),
                rs.getObject(4, UUID.class) == null ? null : new PersonId(rs.getObject(4, UUID.class)))).list();
    }

    @Override
    @Transactional
    public void speichern(List<Ordner> alle) {
        var behalten = new HashSet<UUID>();
        alle.forEach(o -> behalten.add(o.id().wert()));
        var weg = new ArrayList<UUID>();
        for (Ordner o : alle()) if (!behalten.contains(o.id().wert())) weg.add(o.id().wert());
        if (!weg.isEmpty()) jdbc.sql("delete from ordner where id in (:ids)").param("ids", weg).update();
        // Eltern vor Kindern schreiben (Fremdschlüssel); Namensänderungen erst vorläufig, um Konflikte zu vermeiden
        for (Ordner o : sortiertNachTiefe(alle)) {
            jdbc.sql("""
                            insert into ordner (id, elternteil, name, person_id) values (:id, :eltern, :name, :person)
                            on conflict (id) do update set elternteil = excluded.elternteil, name = excluded.name,
                                person_id = excluded.person_id""")
                    .param("id", o.id().wert())
                    .param("eltern", o.elternteil() == null ? null : o.elternteil().wert())
                    .param("name", o.name())
                    .param("person", o.person() == null ? null : o.person().wert())
                    .update();
        }
    }

    private static List<Ordner> sortiertNachTiefe(List<Ordner> alle) {
        var ergebnis = new ArrayList<Ordner>();
        var fertig = new HashSet<OrdnerId>();
        var rest = new ArrayList<>(alle);
        while (!rest.isEmpty()) {
            var runde = rest.stream().filter(o -> o.elternteil() == null || fertig.contains(o.elternteil())).toList();
            if (runde.isEmpty()) throw new IllegalStateException("Ordnerbaum enthält einen Zyklus");
            ergebnis.addAll(runde);
            runde.forEach(o -> fertig.add(o.id()));
            rest.removeAll(runde);
        }
        return ergebnis;
    }
}
