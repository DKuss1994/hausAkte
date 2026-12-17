package de.hausakte.processing.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.processing.OcrSeiten;
import de.hausakte.processing.Seite;
import de.hausakte.processing.Wort;
import tools.jackson.core.type.TypeReference;
import de.hausakte.processing.application.SeitenErgebnis;
import de.hausakte.processing.application.SeitenRepository;
import de.hausakte.processing.domain.Warnung;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/** Speichert je Seite die beste Lesung inkl. Wortpositionen (für die Tabellenerkennung in Schnitt 4). */
public class JdbcSeitenRepository implements SeitenRepository, OcrSeiten {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcSeitenRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    @Transactional
    public void speichern(DokumentId dokument, List<SeitenErgebnis> seiten) {
        jdbc.sql("delete from seite where dokument_id = :id").param("id", dokument.wert()).update();
        for (SeitenErgebnis s : seiten) {
            jdbc.sql("""
                            insert into seite (dokument_id, nr, bild_pfad, warnungen, ecken_gefunden, drehung, variante,
                                               psm, konfidenz, text, woerter)
                            values (:id, :nr, :bild, :warnungen, :ecken, :drehung, :variante, :psm, :konfidenz, :text,
                                    cast(:woerter as jsonb))""")
                    .param("id", dokument.wert()).param("nr", s.nr()).param("bild", s.bildPfad())
                    .param("warnungen", s.warnungen().stream().map(Warnung::name).toArray(String[]::new))
                    .param("ecken", s.eckenGefunden()).param("drehung", s.drehung())
                    .param("variante", s.lesung().variante()).param("psm", s.lesung().psm())
                    .param("konfidenz", Math.round(s.lesung().mittlereKonfidenz() * 100) / 100.0)
                    .param("text", s.lesung().text())
                    .param("woerter", json.writeValueAsString(s.lesung().woerter()))
                    .update();
        }
    }

    @Override
    public List<Seite> seiten(DokumentId dokument) {
        return jdbc.sql("select nr, bild_pfad, woerter from seite where dokument_id = :id order by nr")
                .param("id", dokument.wert())
                .query((rs, i) -> new Seite(rs.getInt("nr"), rs.getString("bild_pfad"),
                        json.readValue(rs.getString("woerter"), new TypeReference<List<Wort>>() { })))
                .list();
    }
}
