package de.hausakte.steuer.adapter;

import de.hausakte.identity.PersonId;
import de.hausakte.identity.Personen;
import de.hausakte.steuer.application.SteuerAusfuellhilfe;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import de.hausakte.jobs.Prioritaet;
import de.hausakte.jobs.Warteschlange;
import de.hausakte.steuer.application.SteuerbelegeSammeln;
import de.hausakte.steuer.domain.Steuerposten;
import de.hausakte.steuer.domain.BescheidLeser;
import java.net.URI;
import java.time.LocalDate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Configuration
class SteuerKonfiguration {

    @Bean
    SteuerAusfuellhilfe steuerAusfuellhilfe(JdbcSteuerBelege belege, JdbcSteuerSpeicher speicher, Personen personen, JdbcSteuerposten posten,
                                            de.hausakte.buchhaltung.Gewinne gewinne) {
        return new SteuerAusfuellhilfe(belege, speicher, personen, posten, gewinne::gewinn);
    }

    @Bean
    SteuerbelegeSammeln steuerbelegeSammeln(JdbcSteuerposten posten, JsonMapper json,
                                            @Value("${hausakte.llm.aktiv:true}") boolean llmAktiv,
                                            @Value("${hausakte.llm.url:http://host.docker.internal:11435}") String llmUrl,
                                            @Value("${hausakte.llm.modell:qwen2.5:7b-instruct}") String modell) {
        return new SteuerbelegeSammeln(posten, llmAktiv ? new OllamaSteuerLeser(URI.create(llmUrl), modell, json) : null);
    }

    /** Reiht eingeordnete, noch nicht (oder mit anderer Art) geprüfte Dokumente zur Steuerprüfung ein. */
    @Component
    static class SteuerPruefungEinreihen {
        private final JdbcClient jdbc;
        private final Warteschlange warteschlange;
        private final LocalDate ab;

        SteuerPruefungEinreihen(JdbcClient jdbc, Warteschlange warteschlange,
                                @Value("${hausakte.steuer.belege-ab:2025-07-01}") LocalDate ab) {
            this.jdbc = jdbc;
            this.warteschlange = warteschlange;
            this.ab = ab;
        }

        @Scheduled(fixedDelayString = "${hausakte.steuer.intervall:2m}", initialDelayString = "60s")
        void einreihen() {
            jdbc.sql("""
                            select d.id from dokument d
                              left join steuer_pruefung p on p.dokument_id = d.id
                             where d.art is not null and d.text is not null
                               and d.status in ('FERTIG', 'BITTE_BESTAETIGEN')
                               and coalesce(d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date) >= :ab
                               and (p.dokument_id is null or p.art is distinct from d.art)
                             limit 200""")
                    .param("ab", ab).query(UUID.class).list()
                    .forEach(id -> warteschlange.einreihen(SteuerbelegeSammeln.SCHRITT, id, Prioritaet.NACHVERARBEITUNG));
        }
    }

    @Repository
    static class JdbcSteuerposten implements SteuerbelegeSammeln.Ablage, SteuerAusfuellhilfe.Postenquelle {
        private final JdbcClient jdbc;
        private final JsonMapper json;

        JdbcSteuerposten(JdbcClient jdbc, JsonMapper json) {
            this.jdbc = jdbc;
            this.json = json;
        }

        @Override
        public Optional<SteuerbelegeSammeln.Beleg> beleg(UUID dokument) {
            return jdbc.sql("""
                            select d.id, d.art, d.text, d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date as erfasst,
                                   (select dp.person_id from dokument_person dp join person p on p.id = dp.person_id
                                     where dp.dokument_id = d.id and p.art = 'MENSCH' limit 1) as person
                              from dokument d where d.id = :id and d.text is not null""")
                    .param("id", dokument)
                    .query((rs, i) -> new SteuerbelegeSammeln.Beleg(rs.getObject("id", UUID.class), rs.getString("art"), rs.getString("text"),
                            rs.getObject("datum", LocalDate.class), rs.getObject("erfasst", LocalDate.class),
                            Optional.ofNullable(rs.getObject("person", UUID.class)).map(PersonId::new)))
                    .optional();
        }

        @Override
        @Transactional
        public void ersetzen(UUID dokument, String art, List<SteuerbelegeSammeln.Posten> neu) {
            jdbc.sql("delete from steuer_posten where dokument_id = :d and status = 'VORSCHLAG'").param("d", dokument).update();
            boolean vonHandBearbeitet = jdbc.sql("select count(*) from steuer_posten where dokument_id = :d").param("d", dokument)
                    .query(Integer.class).single() > 0;
            if (!vonHandBearbeitet) neu.forEach(this::speichern);
            jdbc.sql("""
                            insert into steuer_pruefung (dokument_id, art) values (:d, :a)
                            on conflict (dokument_id) do update set art = excluded.art, geprueft_am = now()""")
                    .param("d", dokument).param("a", art).update();
        }

        private void speichern(SteuerbelegeSammeln.Posten p) {
            jdbc.sql("""
                            insert into steuer_posten (id, dokument_id, jahr, kategorie, cent, person_id, beschreibung, quelle, status)
                            values (:id, :d, :j, :k, :c, :p, :b, :q, :s)""")
                    .param("id", p.id()).param("d", p.dokument()).param("j", p.jahr()).param("k", p.kategorie().name())
                    .param("c", p.cent()).param("p", p.person() == null ? null : p.person().wert()).param("b", p.beschreibung())
                    .param("q", p.quelle()).param("s", p.status()).update();
        }

        @Override
        @Transactional
        public void bescheid(UUID dokument, BescheidLeser.Bescheid b) {
            jdbc.sql("""
                            insert into steuer_bescheid (dokument_id, jahr, datum, einkommensteuer, soli, erstattung, zve, vorlaeufig, hinweise)
                            values (:d, :j, :datum, :est, :soli, :e, :zve, :v, cast(:h as jsonb))
                            on conflict (dokument_id) do update set jahr = excluded.jahr, datum = excluded.datum,
                                einkommensteuer = excluded.einkommensteuer, soli = excluded.soli, erstattung = excluded.erstattung,
                                zve = excluded.zve, vorlaeufig = excluded.vorlaeufig, hinweise = excluded.hinweise, gelesen_am = now()""")
                    .param("d", dokument).param("j", b.jahr()).param("datum", b.datum()).param("est", b.einkommensteuer())
                    .param("soli", b.soli()).param("e", b.erstattung()).param("zve", b.zvE()).param("v", b.vorlaeufig())
                    .param("h", json.writeValueAsString(b.hinweise())).update();
            // Einspruchsfrist als „manuelle“ Frist, damit die Fristen-Erkennung sie beim Neuauswerten nicht entfernt
            b.einspruchsfrist().ifPresent(frist -> {
                String text = "Einspruchsfrist Steuerbescheid " + b.jahr() + " (1 Monat ab Bekanntgabe, Feiertage nicht berücksichtigt)";
                boolean da = jdbc.sql("select count(*) from frist where dokument_id = :d and beschreibung like 'Einspruchsfrist Steuerbescheid%'")
                        .param("d", dokument).query(Integer.class).single() > 0;
                if (!da) {
                    jdbc.sql("insert into frist (id, dokument_id, datum, art, beschreibung, unsicher, erledigt, manuell) "
                                    + "values (:id, :d, :datum, 'FRIST', :t, false, :erledigt, true)")
                            .param("id", UUID.randomUUID()).param("d", dokument).param("datum", frist).param("t", text)
                            .param("erledigt", frist.isBefore(LocalDate.now())).update();
                }
            });
        }

        @Override
        public List<SteuerAusfuellhilfe.BescheidAnsicht> bescheide() {
            return jdbc.sql("select * from steuer_bescheid order by jahr desc, datum desc")
                    .query((rs, i) -> new SteuerAusfuellhilfe.BescheidAnsicht(rs.getObject("dokument_id", UUID.class),
                            new BescheidLeser.Bescheid(rs.getInt("jahr"), rs.getObject("datum", LocalDate.class),
                                    (Long) rs.getObject("einkommensteuer"), (Long) rs.getObject("soli"), (Long) rs.getObject("erstattung"),
                                    (Long) rs.getObject("zve"), rs.getBoolean("vorlaeufig"),
                                    json.readValue(rs.getString("hinweise"), new TypeReference<List<BescheidLeser.Hinweis>>() { }))))
                    .list();
        }

        @Override
        public List<SteuerAusfuellhilfe.PostenAnsicht> posten(int jahr) {
            return jdbc.sql("""
                            select sp.id, sp.dokument_id, sp.jahr, sp.kategorie, sp.cent, sp.person_id, sp.beschreibung, sp.quelle, sp.status,
                                   d.titel, z.kurz
                              from steuer_posten sp join dokument d on d.id = sp.dokument_id
                              left join zusammenfassung z on z.dokument_id = d.id
                             where sp.jahr = :j order by sp.kategorie, coalesce(d.datum, d.erfasst_am::date)""")
                    .param("j", jahr)
                    .query((rs, i) -> new SteuerAusfuellhilfe.PostenAnsicht(new SteuerbelegeSammeln.Posten(rs.getObject("id", UUID.class),
                            rs.getObject("dokument_id", UUID.class), rs.getInt("jahr"), Steuerposten.Kategorie.valueOf(rs.getString("kategorie")),
                            rs.getLong("cent"), Optional.ofNullable(rs.getObject("person_id", UUID.class)).map(PersonId::new).orElse(null),
                            rs.getString("beschreibung"), rs.getString("quelle"), rs.getString("status")),
                            rs.getString("titel"), rs.getString("kurz")))
                    .list();
        }

        @Override
        public void aendern(UUID posten, String status, Long cent) {
            jdbc.sql("update steuer_posten set status = :s, cent = coalesce(:c, cent) where id = :id")
                    .param("s", status).param("c", cent).param("id", posten).update();
        }
    }

    /** Liest Belege direkt aus den Tabellen von archive und dienstplan (nur lesend). */
    @Repository
    static class JdbcSteuerBelege implements SteuerAusfuellhilfe.Belege {
        private final JdbcClient jdbc;

        JdbcSteuerBelege(JdbcClient jdbc) {
            this.jdbc = jdbc;
        }

        @Override
        public List<Bescheinigung> lohnsteuerbescheinigungen() {
            return jdbc.sql("""
                            select d.id, d.text,
                                   (select dp.person_id from dokument_person dp join person p on p.id = dp.person_id
                                     where dp.dokument_id = d.id and p.art = 'MENSCH' limit 1) as person
                              from dokument d
                             where d.text is not null
                               and (d.art = 'lohnsteuerbescheinigung'
                                    or (d.text ilike '%lohnsteuerbescheinigung%' and d.text ilike '%bruttoarbeitslohn%'))""")
                    .query((rs, i) -> new Bescheinigung(rs.getObject("id", UUID.class),
                            Optional.ofNullable(rs.getObject("person", UUID.class)).map(PersonId::new), rs.getString("text")))
                    .list();
        }

        @Override
        public Map<PersonId, Arbeitstage> arbeitstage(int jahr) {
            return jdbc.sql("""
                            select dp.person_id, count(distinct z->>'datum') as tage,
                                   array_agg(distinct extract(month from (z->>'datum')::date)::int) as monate
                              from dienstplan pl
                              join dokument_person dp on dp.dokument_id = pl.dokument_id
                              join person p on p.id = dp.person_id and p.art = 'MENSCH',
                                   jsonb_array_elements(pl.daten->'zeilen') z
                             where z->>'art' = 'DIENST' and z->>'datum' like :jahr
                             group by dp.person_id""")
                    .param("jahr", jahr + "-%")
                    .query((rs, i) -> Map.entry(new PersonId(rs.getObject(1, UUID.class)), new Arbeitstage(rs.getInt(2),
                            Arrays.stream((Integer[]) rs.getArray(3).getArray()).toList())))
                    .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        @Override
        public Map<PersonId, Map<Integer, Long>> gehaltBrutto(int jahr) {
            var ergebnis = new java.util.HashMap<PersonId, Map<Integer, Long>>();
            jdbc.sql("""
                            select dp.person_id, extract(month from g.monat)::int as m,
                                   max((coalesce(g.korrektur->'brutto', g.daten->'brutto')->>'cent')::bigint) as cent
                              from gehaltsabrechnung g
                              join dokument_person dp on dp.dokument_id = g.dokument_id
                              join person p on p.id = dp.person_id and p.art = 'MENSCH'
                             where extract(year from g.monat) = :j
                             group by 1, 2""")
                    .param("j", jahr)
                    .query((rs, i) -> {
                        long c = rs.getLong("cent");
                        ergebnis.computeIfAbsent(new PersonId(rs.getObject(1, UUID.class)), k -> new java.util.TreeMap<>())
                                .put(rs.getInt("m"), rs.wasNull() ? null : c);
                        return null;
                    }).list();
            return ergebnis;
        }

        @Override
        public List<Text> erklaerungen() {
            return jdbc.sql("select id, text from dokument where text like '%Hauptvordruck ESt 1%' order by erfasst_am desc limit 20")
                    .query((rs, i) -> new Text(rs.getObject(1, UUID.class), rs.getString(2))).list();
        }

        @Override
        public List<PersonId> mitArbeitsunterlagen() {
            return jdbc.sql("""
                            select dp.person_id from dokument d
                              join dokument_person dp on dp.dokument_id = d.id
                              join person p on p.id = dp.person_id and p.art = 'MENSCH'
                             where d.art in ('gehaltsabrechnung', 'lohnsteuerbescheinigung', 'arbeitsvertrag')
                             group by dp.person_id order by count(*) desc""")
                    .query((rs, i) -> new PersonId(rs.getObject(1, UUID.class))).list();
        }
    }

    @Repository
    static class JdbcSteuerSpeicher implements SteuerAusfuellhilfe.Speicher {
        private final JdbcClient jdbc;
        private final JsonMapper json;

        JdbcSteuerSpeicher(JdbcClient jdbc, JsonMapper json) {
            this.jdbc = jdbc;
            this.json = json;
        }

        @Override
        public Map<String, String> laden(int jahr) {
            return jdbc.sql("select daten from steuer_angaben where jahr = :j").param("j", jahr)
                    .query((rs, i) -> json.readValue(rs.getString(1), new TypeReference<Map<String, String>>() { }))
                    .optional().orElse(Map.of());
        }

        @Override
        public void speichern(int jahr, Map<String, String> werte) {
            jdbc.sql("""
                            insert into steuer_angaben (jahr, daten) values (:j, cast(:d as jsonb))
                            on conflict (jahr) do update set daten = excluded.daten, geaendert_am = now()""")
                    .param("j", jahr).param("d", json.writeValueAsString(werte)).update();
        }
    }
}
