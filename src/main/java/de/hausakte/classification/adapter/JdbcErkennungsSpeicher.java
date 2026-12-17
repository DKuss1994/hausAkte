package de.hausakte.classification.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.classification.Klaerungen;
import de.hausakte.classification.application.Gedaechtnis;
import de.hausakte.classification.application.Klaerung;
import de.hausakte.classification.application.KlaerungRepository;
import de.hausakte.classification.application.Lernbeispiel;
import de.hausakte.classification.domain.Vorschlag;
import de.hausakte.identity.PersonId;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
class JdbcErkennungsSpeicher implements KlaerungRepository, Gedaechtnis, Klaerungen {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final RowMapper<Klaerung> zeile;

    JdbcErkennungsSpeicher(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
        this.zeile = (rs, i) -> new Klaerung(rs.getObject("id", UUID.class), new DokumentId(rs.getObject("dokument_id", UUID.class)),
                rs.getString("frage"),
                json.readValue(rs.getString("vorschlaege"), new TypeReference<List<Vorschlag>>() { }),
                json.readValue(rs.getString("gruende"), new TypeReference<List<String>>() { }),
                rs.getString("antwort") == null ? null : json.readValue(rs.getString("antwort"), Klaerung.Antwort.class),
                rs.getObject("erstellt", OffsetDateTime.class).toInstant());
    }

    @Override
    public void speichern(Klaerung k) {
        jdbc.sql("""
                        insert into klaerung (id, dokument_id, frage, vorschlaege, gruende, antwort, erstellt)
                        values (:id, :dokument, :frage, cast(:vorschlaege as jsonb), cast(:gruende as jsonb), cast(:antwort as jsonb), :erstellt)
                        on conflict (id) do update set antwort = excluded.antwort""")
                .param("id", k.id()).param("dokument", k.dokument().wert()).param("frage", k.frage())
                .param("vorschlaege", json.writeValueAsString(k.vorschlaege()))
                .param("gruende", json.writeValueAsString(k.gruende()))
                .param("antwort", k.antwort() == null ? null : json.writeValueAsString(k.antwort()))
                .param("erstellt", OffsetDateTime.ofInstant(k.erstellt(), ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<Klaerung> finde(UUID id) {
        return jdbc.sql("select * from klaerung where id = :id").param("id", id).query(zeile).optional();
    }

    @Override
    public List<Klaerung> offene() {
        return jdbc.sql("select * from klaerung where antwort is null order by erstellt").query(zeile).list();
    }

    @Override
    public Optional<Klaerung> offeneFuer(DokumentId dokument) {
        return jdbc.sql("select * from klaerung where antwort is null and dokument_id = :d").param("d", dokument.wert())
                .query(zeile).optional();
    }

    @Override
    public int anzahlOffen() {
        return jdbc.sql("select count(*) from klaerung where antwort is null").query(Integer.class).single();
    }

    @Override
    public int anzahlZuBestaetigen() {
        return jdbc.sql("select count(*) from dokument where status = 'BITTE_BESTAETIGEN' and art is not null").query(Integer.class).single();
    }

    @Override
    public Map<PersonId, List<String>> nummern() {
        var map = new HashMap<PersonId, List<String>>();
        jdbc.sql("select person_id, nummer from person_nummer").query(rs -> {
            map.computeIfAbsent(new PersonId(rs.getObject(1, UUID.class)), p -> new ArrayList<>()).add(rs.getString(2));
        });
        return map;
    }

    @Override
    public void nummerMerken(PersonId person, String nummer) {
        jdbc.sql("insert into person_nummer (person_id, nummer) values (:p, :n) on conflict do nothing")
                .param("p", person.wert()).param("n", nummer).update();
    }

    @Override
    public void beispielMerken(Lernbeispiel b) {
        jdbc.sql("""
                insert into lernbeispiel (quelle, art, text, person_id, absender) values (:q, :a, :t, :p, :k)
                on conflict (quelle) do update set art = excluded.art, text = excluded.text, person_id = excluded.person_id,
                                                   absender = excluded.absender""")
                .param("q", b.quelle()).param("a", b.art()).param("t", b.text())
                .param("p", b.person() == null ? null : b.person().wert())
                .param("k", b.absender().stream().sorted().toArray(String[]::new)).update();
    }

    /** Die neuesten 500 Beispiele. Fehlende Absender-Kennzeichen (ältere Beispiele) werden aus dem ganzen Dokument nachgetragen. */
    @Override
    public List<Lernbeispiel> beispiele() {
        return jdbc.sql("""
                        select l.quelle, l.art, l.text, l.person_id, l.absender, case when l.absender is null then d.text end as volltext
                        from lernbeispiel l left join dokument d on d.id::text = l.quelle
                        order by l.erstellt desc limit 500""")
                .query((rs, i) -> {
                    UUID person = rs.getObject("person_id", UUID.class);
                    java.sql.Array absender = rs.getArray("absender");
                    String text = rs.getString("text");
                    if (absender != null) {
                        return new Lernbeispiel(rs.getString("quelle"), rs.getString("art"), text, person == null ? null : new PersonId(person),
                                new java.util.HashSet<>(java.util.Arrays.asList((String[]) absender.getArray())));
                    }
                    String voll = rs.getString("volltext");
                    return Lernbeispiel.aus(rs.getString("quelle"), rs.getString("art"), voll == null ? text : voll,
                            person == null ? null : new PersonId(person));
                }).list();
    }

    private volatile Set<String> allgemein;
    private volatile long allgemeinBerechnet;

    /** Aus allen eingeordneten Dokumenten des Archivs; höchstens alle zehn Minuten neu berechnet. */
    @Override
    public Set<String> allgemeineKennzeichen() {
        if (allgemein == null || System.currentTimeMillis() - allgemeinBerechnet > 600_000) {
            var paare = jdbc.sql("select art, text from dokument where art is not null and text is not null")
                    .query((rs, i) -> Map.entry(rs.getString("art"), de.hausakte.classification.domain.Absender.kennzeichen(rs.getString("text"))))
                    .list();
            allgemein = de.hausakte.classification.application.AusBeispielenLernen.allgemeineKennzeichen(paare);
            allgemeinBerechnet = System.currentTimeMillis();
        }
        return allgemein;
    }

    /** Trägt fehlende Absender-Kennzeichen nach (einmalig nach dem Einspielen von V20). */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    void absenderNachtragen() {
        var fehlend = jdbc.sql("select count(*) from lernbeispiel where absender is null").query(Integer.class).single();
        if (fehlend == 0) return;
        for (Lernbeispiel b : beispiele()) {
            jdbc.sql("update lernbeispiel set absender = :k where quelle = :q and absender is null")
                    .param("k", b.absender().stream().sorted().toArray(String[]::new)).param("q", b.quelle()).update();
        }
    }
}
