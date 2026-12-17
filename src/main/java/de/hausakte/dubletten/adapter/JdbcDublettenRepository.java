package de.hausakte.dubletten.adapter;

import de.hausakte.dubletten.application.DublettenRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
class JdbcDublettenRepository implements DublettenRepository {

    /** Neuer = später erfasst. */
    private static final String PAARE = """
            select p.id, p.aehnlichkeit,
                   case when a.erfasst_am >= b.erfasst_am then a.id else b.id end as neuer,
                   case when a.erfasst_am >= b.erfasst_am then a.titel else b.titel end as neuer_titel,
                   case when a.erfasst_am >= b.erfasst_am then b.id else a.id end as aelter,
                   case when a.erfasst_am >= b.erfasst_am then b.titel else a.titel end as aelter_titel
            from dublette p join dokument a on a.id = p.dokument_a join dokument b on b.id = p.dokument_b
            where not p.keine and not a.kann_weg and not b.kann_weg
            """;
    private static final RowMapper<Paar> ZEILE = (rs, i) -> new Paar(rs.getObject("id", UUID.class),
            rs.getObject("neuer", UUID.class), rs.getString("neuer_titel"), rs.getObject("aelter", UUID.class),
            rs.getString("aelter_titel"), rs.getDouble("aehnlichkeit"));

    private final JdbcClient jdbc;

    JdbcDublettenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String text(UUID dokument) {
        return jdbc.sql("select text from dokument where id = :id").param("id", dokument).query(String.class).optional().orElse(null);
    }

    @Override
    public List<Kandidat> kandidaten(UUID dokument, int laenge) {
        return jdbc.sql("""
                        select id, text from dokument
                        where id <> :id and text is not null and length(text) between :von and :bis
                        order by erfasst_am desc limit 3000""")
                .param("id", dokument).param("von", (int) (laenge * 0.7)).param("bis", (int) Math.ceil(laenge / 0.7))
                .query((rs, i) -> new Kandidat(rs.getObject(1, UUID.class), rs.getString(2))).list();
    }

    @Override
    public void merken(UUID dokument, UUID gleicht, double aehnlichkeit) {
        UUID a = dokument.compareTo(gleicht) < 0 ? dokument : gleicht;
        UUID b = a == dokument ? gleicht : dokument;
        // Postgres vergleicht UUIDs bytweise wie Java nicht immer – daher least/greatest in SQL
        jdbc.sql("""
                        insert into dublette (id, dokument_a, dokument_b, aehnlichkeit)
                        values (:id, least(:a::uuid, :b::uuid), greatest(:a::uuid, :b::uuid), :ae)
                        on conflict (dokument_a, dokument_b) do nothing""")
                .param("id", UUID.randomUUID()).param("a", a).param("b", b).param("ae", Math.min(aehnlichkeit, 1.0)).update();
    }

    @Override
    public void keineDublette(UUID paar) {
        jdbc.sql("update dublette set keine = true where id = :id").param("id", paar).update();
    }

    @Override
    public List<Paar> offene() {
        return jdbc.sql(PAARE + "order by greatest(a.erfasst_am, b.erfasst_am) desc").query(ZEILE).list();
    }

    @Override
    public List<Paar> offeneFuer(UUID dokument) {
        return jdbc.sql(PAARE + "and (p.dokument_a = :d or p.dokument_b = :d)").param("d", dokument).query(ZEILE).list();
    }
}
