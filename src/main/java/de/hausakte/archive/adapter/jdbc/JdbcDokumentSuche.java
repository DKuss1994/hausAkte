package de.hausakte.archive.adapter.jdbc;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.OrdnerId;
import de.hausakte.archive.application.DokumentSuche;
import de.hausakte.archive.domain.Status;
import de.hausakte.archive.domain.Suchanfrage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Suche mit PostgreSQL: deutsche Volltextsuche (Wortstämme, „Abrechnungen“ findet „Abrechnung“) und Trigramme für
 * Tippfehler (Operator {@code <%}); Treffer-Ausschnitte per ts_headline.
 */
@Repository
class JdbcDokumentSuche implements DokumentSuche {

    private static final String AUSSCHNITT = "StartSel=\u0001, StopSel=\u0002, MaxFragments=2, MaxWords=18, MinWords=6, "
            + "FragmentDelimiter=\" … \"";
    private final JdbcClient jdbc;

    JdbcDokumentSuche(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Treffer> suche(Suchanfrage a, List<OrdnerId> ordner, int hoechstens) {
        List<Treffer> genau = suche(a, ordner, hoechstens, false);
        // Nichts gefunden? Dann jedes Wort einzeln, auch als Teil zusammengesetzter Wörter („Kündigung“ → „Vertragskündigung“)
        return !genau.isEmpty() || a.text() == null ? genau : suche(a, ordner, hoechstens, true);
    }

    private List<Treffer> suche(Suchanfrage a, List<OrdnerId> ordner, int hoechstens, boolean jedesWort) {
        Map<String, Object> p = new HashMap<>();
        var sql = new StringBuilder("select d.id, d.titel, d.art, d.status, d.vorschau_pfad is not null as vorschau, d.erfasst_am, ")
                .append("coalesce(d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date) as tag, ");
        if (a.text() != null && jedesWort) {
            String[] woerter = a.text().split("\\s+");
            p.put("q", a.text());
            p.put("optionen", AUSSCHNITT);
            var bedingungen = new java.util.ArrayList<String>();
            var rang = new java.util.ArrayList<String>();
            for (int i = 0; i < woerter.length; i++) {
                p.put("w" + i, woerter[i]);
                bedingungen.add("(d.suchvektor @@ plainto_tsquery('german', :w" + i + ") or :w" + i + " <% d.text or :w" + i + " <% d.titel)");
                rang.add("greatest(word_similarity(:w" + i + ", d.titel), word_similarity(:w" + i + ", coalesce(d.text, '')))");
            }
            p.put("oder", String.join(" or ", woerter));
            sql.append("ts_headline('german', coalesce(d.text, d.titel), websearch_to_tsquery('german', :oder), :optionen) as ausschnitt, ");
            sql.append(String.join(" + ", rang)).append(" as rang from dokument d where (").append(String.join(" or ", bedingungen)).append(")");
        } else if (a.text() != null) {
            p.put("q", a.text());
            p.put("optionen", AUSSCHNITT);
            sql.append("ts_headline('german', coalesce(d.text, d.titel), websearch_to_tsquery('german', :q), :optionen) as ausschnitt, ")
                    .append("ts_rank(d.suchvektor, websearch_to_tsquery('german', :q)) * 2 ")
                    .append("+ greatest(word_similarity(:q, d.titel), word_similarity(:q, coalesce(d.text, ''))) as rang ")
                    .append("from dokument d where (d.suchvektor @@ websearch_to_tsquery('german', :q) or :q <% d.titel ")
                    .append("or :q <% d.text)");
        } else {
            sql.append("left(coalesce(d.text, ''), 160) as ausschnitt, 0 as rang from dokument d where true");
        }
        if (a.person() != null) {
            sql.append(" and exists (select 1 from dokument_person dp where dp.dokument_id = d.id and dp.person_id = :person)");
            p.put("person", a.person().wert());
        }
        if (!ordner.isEmpty()) {
            sql.append(" and d.ordner_id in (:ordner)");
            p.put("ordner", ordner.stream().map(OrdnerId::wert).toList());
        }
        if (a.art() != null) {
            sql.append(" and d.art = :art");
            p.put("art", a.art());
        }
        if (a.von() != null) {
            sql.append(" and coalesce(d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date) >= :von");
            p.put("von", Date.valueOf(a.von()));
        }
        if (a.bis() != null) {
            sql.append(" and coalesce(d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date) <= :bis");
            p.put("bis", Date.valueOf(a.bis()));
        }
        if (!a.status().isEmpty()) {
            sql.append(" and d.status in (:status)");
            p.put("status", a.status().stream().map(Enum::name).toList());
        }
        sql.append(switch (a.sortierung()) {
            case RELEVANZ -> " order by rang desc, tag desc";
            case DATUM -> " order by tag desc, d.erfasst_am desc";
            case HINZUGEFUEGT -> " order by d.erfasst_am desc";
            case TITEL -> " order by lower(d.titel)";
        });
        sql.append(" limit :limit");
        p.put("limit", hoechstens);
        return jdbc.sql(sql.toString()).params(p).query((rs, i) -> new Treffer(new DokumentId(rs.getObject("id", UUID.class)),
                rs.getString("titel"), rs.getString("ausschnitt"), rs.getDate("tag").toLocalDate(), rs.getString("art"),
                Status.valueOf(rs.getString("status")), rs.getBoolean("vorschau"),
                rs.getObject("erfasst_am", OffsetDateTime.class).toInstant())).list();
    }

    @Override
    public List<Bestand> bestand() {
        var personen = new HashMap<UUID, java.util.Set<de.hausakte.identity.PersonId>>();
        jdbc.sql("select dokument_id, person_id from dokument_person").query(rs -> {
            personen.computeIfAbsent(rs.getObject(1, UUID.class), k -> new java.util.HashSet<>())
                    .add(new de.hausakte.identity.PersonId(rs.getObject(2, UUID.class)));
        });
        return jdbc.sql("""
                        select id, titel, ordner_id, art, status, coalesce(datum, (erfasst_am at time zone 'Europe/Berlin')::date) as tag,
                               substring(text from '(?:für|Kalenderjahr|Veranlagungszeitraum|Steuerjahr|Jahr)\\s+(20[0-9][0-9])') as jahr_im_text
                        from dokument where not kann_weg""")
                .query((rs, i) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    UUID ordner = rs.getObject("ordner_id", UUID.class);
                    return new Bestand(new DokumentId(id), rs.getString("titel"), ordner == null ? null : new OrdnerId(ordner),
                            rs.getString("art"), Status.valueOf(rs.getString("status")), rs.getDate("tag").toLocalDate(),
                            personen.getOrDefault(id, java.util.Set.of()),
                            rs.getString("jahr_im_text") == null ? null : Integer.valueOf(rs.getString("jahr_im_text")));
                }).list();
    }
}
