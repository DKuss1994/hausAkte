package de.hausakte.dienstplan.adapter;

import de.hausakte.archive.DokumentId;
import de.hausakte.dienstplan.Dienstplaene;
import de.hausakte.dienstplan.GeplanterDienst;
import de.hausakte.dienstplan.application.DienstplanRepository;
import de.hausakte.dienstplan.domain.DienstplanZeile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Date;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@Component
class DienstplaeneAbfrage implements Dienstplaene {

    private final JdbcClient jdbc;
    private final DienstplanRepository plaene;

    DienstplaeneAbfrage(JdbcClient jdbc, DienstplanRepository plaene) {
        this.jdbc = jdbc;
        this.plaene = plaene;
    }

    @Override
    public List<GeplanterDienst> dienste(YearMonth monat) {
        return jdbc.sql("""
                        select dokument_id from dienstplan where von >= :anfang and von <= :ende
                        order by ausgewertet_am desc limit 1""")
                .param("anfang", Date.valueOf(monat.atDay(1))).param("ende", Date.valueOf(monat.atEndOfMonth()))
                .query(UUID.class).optional()
                .flatMap(id -> plaene.finde(new DokumentId(id)))
                .map(p -> p.zeilen().stream()
                        .filter(z -> z.istDienst() && z.datum() != null && z.beginn() != null && z.ende() != null && z.stundenMin() != null)
                        .map(DienstplaeneAbfrage::dienst).toList())
                .orElse(List.of());
    }

    private static GeplanterDienst dienst(DienstplanZeile z) {
        return new GeplanterDienst(z.datum(), z.dienst(), z.beginn(), z.ende(), z.stundenMin());
    }
}
