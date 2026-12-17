package de.hausakte.fristen.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.fristen.application.FristRepository;
import de.hausakte.fristen.domain.Frist;
import de.hausakte.fristen.domain.Fristart;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Time;
import java.util.List;
import java.util.UUID;

@Repository
class JdbcFristRepository implements FristRepository {

    private static final String AUSWAHL = "select f.*, d.titel from frist f join dokument d on d.id = f.dokument_id ";
    private static final RowMapper<Gespeichert> ZEILE = (rs, i) -> new Gespeichert(rs.getObject("id", UUID.class),
            new DokumentId(rs.getObject("dokument_id", UUID.class)), rs.getString("titel"),
            new Frist(rs.getDate("datum").toLocalDate(), rs.getTime("uhrzeit") == null ? null : rs.getTime("uhrzeit").toLocalTime(),
                    Fristart.valueOf(rs.getString("art")), rs.getString("beschreibung"), rs.getBoolean("unsicher")),
            rs.getBoolean("erledigt"), rs.getBoolean("manuell"));

    private final JdbcClient jdbc;

    JdbcFristRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void erkannteErsetzen(DokumentId dokument, List<Frist> fristen) {
        jdbc.sql("delete from frist where dokument_id = :d and not manuell and not erledigt").param("d", dokument.wert()).update();
        for (Frist f : fristen) {
            boolean schonDa = jdbc.sql("select count(*) from frist where dokument_id = :d and datum = :datum and art = :art")
                    .param("d", dokument.wert()).param("datum", Date.valueOf(f.datum())).param("art", f.art().name())
                    .query(Integer.class).single() > 0;
            if (!schonDa) einfuegen(dokument, f, false);
        }
    }

    @Override
    public void manuellAnlegen(DokumentId dokument, Frist frist) {
        einfuegen(dokument, frist, true);
    }

    @Override
    public void erledigt(UUID id, boolean erledigt) {
        jdbc.sql("update frist set erledigt = :e where id = :id").param("e", erledigt).param("id", id).update();
    }

    @Override
    public List<Gespeichert> alle() {
        return jdbc.sql(AUSWAHL + "order by f.erledigt, f.datum").query(ZEILE).list();
    }

    @Override
    public List<Gespeichert> fuerDokument(DokumentId dokument) {
        return jdbc.sql(AUSWAHL + "where f.dokument_id = :d order by f.datum").param("d", dokument.wert()).query(ZEILE).list();
    }

    private void einfuegen(DokumentId dokument, Frist f, boolean manuell) {
        jdbc.sql("""
                        insert into frist (id, dokument_id, datum, uhrzeit, art, beschreibung, unsicher, manuell)
                        values (:id, :d, :datum, :uhrzeit, :art, :text, :unsicher, :manuell)""")
                .param("id", UUID.randomUUID()).param("d", dokument.wert()).param("datum", Date.valueOf(f.datum()))
                .param("uhrzeit", f.uhrzeit() == null ? null : Time.valueOf(f.uhrzeit())).param("art", f.art().name())
                .param("text", f.beschreibung()).param("unsicher", f.unsicher()).param("manuell", manuell).update();
    }
}
