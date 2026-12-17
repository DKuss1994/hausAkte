package de.hausakte.archive.adapter.jdbc;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.application.DokumentRepository;
import de.hausakte.archive.domain.Dokument;
import de.hausakte.archive.domain.Original;
import de.hausakte.archive.domain.Status;
import de.hausakte.archive.domain.Einordnung;
import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.domain.Verarbeitung;
import de.hausakte.identity.PersonId;
import de.hausakte.shared.Dateiformat;
import de.hausakte.shared.Pruefsumme;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
class JdbcDokumentRepository implements DokumentRepository {

    private record Kopf(UUID id, String titel, Status status, Instant erfasstAm, String erfasstVon,
                        Verarbeitung verarbeitung, Einordnung einordnung) {
    }

    private final JdbcClient jdbc;

    JdbcDokumentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void speichern(Dokument d) {
        UUID id = d.id().wert();
        Verarbeitung v = d.verarbeitung();
        jdbc.sql("""
                        insert into dokument (id, titel, status, erfasst_am, erfasst_von,
                                              text, pdf_pfad, vorschau_pfad, warnungen, konfidenz, fehlergrund,
                                              art, ordner_id, kann_weg)
                        values (:id, :titel, :status, :erfasstAm, :erfasstVon,
                                :text, :pdfPfad, :vorschauPfad, :warnungen, :konfidenz, :fehlergrund,
                                :art, :ordner, :kannWeg)
                        on conflict (id) do update set titel = excluded.titel, status = excluded.status,
                            text = excluded.text, pdf_pfad = excluded.pdf_pfad, vorschau_pfad = excluded.vorschau_pfad,
                            warnungen = excluded.warnungen, konfidenz = excluded.konfidenz,
                            fehlergrund = excluded.fehlergrund, art = excluded.art, ordner_id = excluded.ordner_id,
                            kann_weg = excluded.kann_weg""")
                .param("id", id).param("titel", d.titel()).param("status", d.status().name())
                .param("erfasstAm", OffsetDateTime.ofInstant(d.erfasstAm(), ZoneOffset.UTC))
                .param("erfasstVon", d.erfasstVon())
                .param("text", v.text()).param("pdfPfad", v.pdfPfad()).param("vorschauPfad", v.vorschauPfad())
                .param("warnungen", v.warnungen().toArray(String[]::new))
                .param("konfidenz", v.konfidenz()).param("fehlergrund", v.fehlergrund())
                .param("art", d.art()).param("ordner", d.ordner() == null ? null : d.ordner().wert())
                .param("kannWeg", d.kannWeg())
                .update();
        jdbc.sql("delete from dokument_person where dokument_id = :id").param("id", id).update();
        for (PersonId person : d.personen()) {
            jdbc.sql("insert into dokument_person (dokument_id, person_id) values (:id, :person)")
                    .param("id", id).param("person", person.wert()).update();
        }
        for (Original o : d.originale()) {
            jdbc.sql("""
                            insert into original (dokument_id, nr, dateiname, format, groesse, sha256, pfad)
                            values (:id, :nr, :dateiname, :format, :groesse, :sha256, :pfad)
                            on conflict (dokument_id, nr) do nothing""")
                    .param("id", id).param("nr", o.nr()).param("dateiname", o.dateiname())
                    .param("format", o.format().name()).param("groesse", o.groesse())
                    .param("sha256", o.pruefsumme().hex()).param("pfad", o.pfad())
                    .update();
        }
    }

    @Override
    public Optional<Dokument> finde(DokumentId id) {
        return laden(List.of(id.wert())).stream().findFirst();
    }

    /** Originale behalten beim Zusammenführen ihren Pfad, der die ursprüngliche Dokument-ID enthält. */
    @Override
    public Optional<DokumentId> aktuellesDokument(DokumentId id) {
        return jdbc.sql("""
                        select id from dokument where id = :id
                        union all
                        select dokument_id from original where pfad like '%/' || :text || '-%'
                        limit 1""")
                .param("id", id.wert()).param("text", id.wert().toString())
                .query((rs, i) -> new DokumentId(rs.getObject(1, UUID.class))).optional();
    }

    @Override
    public Optional<DokumentId> findeNachPruefsumme(Pruefsumme pruefsumme) {
        return jdbc.sql("select dokument_id from original where sha256 = :sha256 limit 1")
                .param("sha256", pruefsumme.hex())
                .query((rs, i) -> new DokumentId(rs.getObject(1, UUID.class)))
                .optional();
    }

    @Override
    public List<Dokument> imOrdner(OrdnerId ordner) {
        return laden(jdbc.sql("select id from dokument where ordner_id = :o order by erfasst_am desc")
                .param("o", ordner.wert()).query((rs, i) -> rs.getObject(1, UUID.class)).list());
    }

    @Override
    public List<Dokument> ohneOrdner() {
        return laden(jdbc.sql("select id from dokument where ordner_id is null and not kann_weg order by erfasst_am desc")
                .query((rs, i) -> rs.getObject(1, UUID.class)).list());
    }

    @Override
    public List<Dokument> kannWeg() {
        return laden(jdbc.sql("select id from dokument where kann_weg order by erfasst_am desc")
                .query((rs, i) -> rs.getObject(1, UUID.class)).list());
    }

    @Override
    public Map<OrdnerId, Integer> anzahlJeOrdner() {
        var anzahl = new HashMap<OrdnerId, Integer>();
        jdbc.sql("select ordner_id, count(*) from dokument where ordner_id is not null group by ordner_id")
                .query(rs -> { anzahl.put(new OrdnerId(rs.getObject(1, UUID.class)), rs.getInt(2)); });
        return anzahl;
    }

    @Override
    public void stapelSetzen(DokumentId id, UUID stapel, int position) {
        jdbc.sql("update dokument set stapel_id = :s, stapel_pos = :p where id = :id")
                .param("s", stapel).param("p", position).param("id", id.wert()).update();
    }

    @Override
    public Optional<UUID> stapelVon(DokumentId id) {
        return jdbc.sql("select stapel_id from dokument where id = :id and stapel_id is not null").param("id", id.wert())
                .query(UUID.class).optional();
    }

    @Override
    public List<DokumentId> imStapel(UUID stapel) {
        return jdbc.sql("select id from dokument where stapel_id = :s order by stapel_pos, erfasst_am").param("s", stapel)
                .query((rs, i) -> new DokumentId(rs.getObject(1, UUID.class))).list();
    }

    @Override
    public boolean stapelVerarbeitet(UUID stapel) {
        return jdbc.sql("select count(*) from dokument where stapel_id = :s and status in ('WARTET', 'LAEUFT')").param("s", stapel)
                .query(Integer.class).single() == 0;
    }

    @Override
    public void stapelAbschliessen(UUID stapel) {
        jdbc.sql("update dokument set stapel_id = null where stapel_id = :s").param("s", stapel).update();
    }

    @Override
    public void datumSetzen(DokumentId id, java.time.LocalDate datum) {
        jdbc.sql("update dokument set datum = :d where id = :id").param("d", datum == null ? null : java.sql.Date.valueOf(datum))
                .param("id", id.wert()).update();
    }

    @Override
    public void loeschen(DokumentId id) {
        jdbc.sql("delete from dokument where id = :id").param("id", id.wert()).update();
    }

    @Override
    public List<Dokument> neueste(int anzahl) {
        List<UUID> ids = jdbc.sql("select id from dokument order by erfasst_am desc limit :anzahl")
                .param("anzahl", anzahl)
                .query((rs, i) -> rs.getObject(1, UUID.class))
                .list();
        return laden(ids);
    }

    /** Lädt mehrere Dokumente mit drei Abfragen statt einer pro Dokument; Reihenfolge wie {@code ids}. */
    private List<Dokument> laden(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        Map<UUID, Kopf> koepfe = new HashMap<>();
        jdbc.sql("select * from dokument where id in (:ids)")
                .param("ids", ids)
                .query((rs, i) -> new Kopf(rs.getObject("id", UUID.class), rs.getString("titel"),
                        Status.valueOf(rs.getString("status")),
                        rs.getObject("erfasst_am", OffsetDateTime.class).toInstant(), rs.getString("erfasst_von"),
                        new Verarbeitung(rs.getString("text"), rs.getString("pdf_pfad"), rs.getString("vorschau_pfad"),
                                List.of((String[]) rs.getArray("warnungen").getArray()),
                                rs.getBigDecimal("konfidenz") == null ? null : rs.getBigDecimal("konfidenz").doubleValue(),
                                rs.getString("fehlergrund")),
                        new Einordnung(rs.getString("art"),
                                rs.getObject("ordner_id", UUID.class) == null ? null : new OrdnerId(rs.getObject("ordner_id", UUID.class)),
                                rs.getBoolean("kann_weg"))))
                .list().forEach(k -> koepfe.put(k.id(), k));
        Map<UUID, Set<PersonId>> personen = new HashMap<>();
        jdbc.sql("select dokument_id, person_id from dokument_person where dokument_id in (:ids)")
                .param("ids", ids)
                .query(rs -> {
                    personen.computeIfAbsent(rs.getObject(1, UUID.class), k -> new HashSet<>())
                            .add(new PersonId(rs.getObject(2, UUID.class)));
                });
        Map<UUID, List<Original>> originale = new HashMap<>();
        jdbc.sql("select * from original where dokument_id in (:ids) order by nr")
                .param("ids", ids)
                .query(rs -> {
                    originale.computeIfAbsent(rs.getObject("dokument_id", UUID.class), k -> new ArrayList<>())
                            .add(new Original(rs.getInt("nr"), rs.getString("dateiname"),
                                    Dateiformat.valueOf(rs.getString("format")), rs.getLong("groesse"),
                                    Pruefsumme.ausHex(rs.getString("sha256")), rs.getString("pfad")));
                });
        return ids.stream().filter(koepfe::containsKey).map(id -> {
            Kopf k = koepfe.get(id);
            return new Dokument(new DokumentId(id), k.titel(), k.status(), personen.getOrDefault(id, Set.of()),
                    k.erfasstAm(), k.erfasstVon(), originale.getOrDefault(id, List.of()), k.verarbeitung(), k.einordnung());
        }).toList();
    }
}
