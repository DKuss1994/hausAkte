package de.hausakte.buchhaltung.adapter;

import de.hausakte.buchhaltung.Gewinne;
import de.hausakte.buchhaltung.application.Buchhaltung;
import de.hausakte.buchhaltung.domain.Buchung;
import de.hausakte.buchhaltung.domain.Kategorie;
import de.hausakte.buchhaltung.domain.Rechnung;
import de.hausakte.identity.PersonId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Repository
class JdbcBuchhaltung implements Buchhaltung.Speicher, Gewinne {

    private final JdbcClient jdbc;

    JdbcBuchhaltung(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Kunden ----------

    @Override
    public List<Rechnung.Kunde> kunden() {
        return jdbc.sql("select id, name, anschrift, email from kunde order by lower(name)").query((rs, i) -> kunde(rs, i)).list();
    }

    @Override
    public Optional<Rechnung.Kunde> kunde(UUID id) {
        return jdbc.sql("select id, name, anschrift, email from kunde where id = :id").param("id", id).query((rs, i) -> kunde(rs, i)).optional();
    }

    @Override
    public void kundeSpeichern(Rechnung.Kunde k) {
        jdbc.sql("""
                        insert into kunde (id, name, anschrift, email) values (:id, :n, :a, :e)
                        on conflict (id) do update set name = excluded.name, anschrift = excluded.anschrift, email = excluded.email""")
                .param("id", k.id()).param("n", k.name()).param("a", k.anschrift()).param("e", k.email()).update();
    }

    private Rechnung.Kunde kunde(ResultSet rs, int i) throws SQLException {
        return new Rechnung.Kunde(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("anschrift"), rs.getString("email"));
    }

    // ---------- Rechnungen ----------

    private static final String RECHNUNG = """
            select r.*, k.name as k_name, k.anschrift as k_anschrift, k.email as k_email
              from rechnung r join kunde k on k.id = r.kunde_id""";

    @Override
    public List<Rechnung> rechnungen(int jahr) {
        return jdbc.sql(RECHNUNG + " where coalesce(extract(year from r.rechnungsdatum), extract(year from r.erstellt_am)) = :j"
                        + " order by r.nummer nulls first, r.erstellt_am desc")
                .param("j", jahr).query((rs, i) -> rechnung(rs, i)).list();
    }

    @Override
    public Optional<Rechnung> rechnung(UUID id) {
        return jdbc.sql(RECHNUNG + " where r.id = :id").param("id", id).query((rs, i) -> rechnung(rs, i)).optional();
    }

    private Rechnung rechnung(ResultSet rs, int i) throws SQLException {
        UUID id = rs.getObject("id", UUID.class);
        var positionen = jdbc.sql("select nr, beschreibung, menge, einheit, einzelpreis_cent from rechnung_position where rechnung_id = :id order by nr")
                .param("id", id)
                .query((p, j) -> new Rechnung.Position(p.getInt("nr"), p.getString("beschreibung"), p.getBigDecimal("menge"),
                        p.getString("einheit"), p.getLong("einzelpreis_cent"))).list();
        return new Rechnung(id, rs.getString("nummer"),
                new Rechnung.Kunde(rs.getObject("kunde_id", UUID.class), rs.getString("k_name"), rs.getString("k_anschrift"), rs.getString("k_email")),
                rs.getObject("rechnungsdatum", LocalDate.class), rs.getString("leistungszeitraum"), Rechnung.Status.valueOf(rs.getString("status")),
                rs.getObject("bezahlt_am", LocalDate.class), rs.getObject("storno_zu", UUID.class), rs.getObject("dokument_id", UUID.class), positionen);
    }

    @Override
    @Transactional
    public void entwurfSpeichern(Rechnung r) {
        jdbc.sql("""
                        insert into rechnung (id, kunde_id, leistungszeitraum, status, storno_zu) values (:id, :k, :l, 'ENTWURF', :s)
                        on conflict (id) do update set kunde_id = excluded.kunde_id, leistungszeitraum = excluded.leistungszeitraum
                        where rechnung.status = 'ENTWURF'""")
                .param("id", r.id()).param("k", r.kunde().id()).param("l", r.leistungszeitraum()).param("s", r.stornoZu()).update();
        jdbc.sql("delete from rechnung_position where rechnung_id = :id").param("id", r.id()).update();
        for (var p : r.positionen()) {
            jdbc.sql("insert into rechnung_position (rechnung_id, nr, beschreibung, menge, einheit, einzelpreis_cent) values (:r, :n, :b, :m, :e, :p)")
                    .param("r", r.id()).param("n", p.nr()).param("b", p.beschreibung()).param("m", p.menge()).param("e", p.einheit())
                    .param("p", p.einzelpreisCent()).update();
        }
    }

    @Override
    public void entwurfLoeschen(UUID id) {
        jdbc.sql("delete from rechnung where id = :id and status = 'ENTWURF'").param("id", id).update();
    }

    @Override
    public int naechsteNummer(int jahr) {
        return jdbc.sql("""
                        insert into rechnungsnummer (jahr, letzte) values (:j, 1)
                        on conflict (jahr) do update set letzte = rechnungsnummer.letzte + 1
                        returning letzte""")
                .param("j", jahr).query(Integer.class).single();
    }

    @Override
    public void gestellt(UUID id, String nummer, LocalDate datum, UUID dokumentId) {
        jdbc.sql("update rechnung set nummer = :n, rechnungsdatum = :d, dokument_id = :dok, status = 'GESTELLT' where id = :id and status = 'ENTWURF'")
                .param("n", nummer).param("d", datum).param("dok", dokumentId).param("id", id).update();
    }

    @Override
    public void status(UUID id, Rechnung.Status status, LocalDate bezahltAm) {
        jdbc.sql("update rechnung set status = :s, bezahlt_am = :b where id = :id")
                .param("s", status.name()).param("b", bezahltAm).param("id", id).update();
    }

    // ---------- Buchungen ----------

    @Override
    public void buchen(Buchung b) {
        jdbc.sql("""
                        insert into buchung (id, datum, art, kategorie, cent, beschreibung, beleg_id, rechnung_id, storno_zu, person_id, erstellt_von)
                        values (:id, :d, :a, :k, :c, :b, :beleg, :r, :s, :p, :v)""")
                .param("id", b.id()).param("d", b.datum()).param("a", b.kategorie().einnahme ? "EINNAHME" : "AUSGABE")
                .param("k", b.kategorie().name()).param("c", b.cent()).param("b", b.beschreibung()).param("beleg", b.belegId())
                .param("r", b.rechnungId()).param("s", b.stornoZu()).param("p", b.personId()).param("v", b.erstelltVon()).update();
    }

    @Override
    public List<Buchung> buchungen(int jahr) {
        return jdbc.sql("select * from buchung where extract(year from datum) = :j order by datum, erstellt_am")
                .param("j", jahr).query((rs, i) -> buchung(rs, i)).list();
    }

    @Override
    public Optional<Buchung> buchung(UUID id) {
        return jdbc.sql("select * from buchung where id = :id").param("id", id).query((rs, i) -> buchung(rs, i)).optional();
    }

    @Override
    public boolean storniert(UUID buchung) {
        return jdbc.sql("select count(*) from buchung where storno_zu = :id").param("id", buchung).query(Integer.class).single() > 0;
    }

    private Buchung buchung(ResultSet rs, int i) throws SQLException {
        return new Buchung(rs.getObject("id", UUID.class), rs.getObject("datum", LocalDate.class), Kategorie.valueOf(rs.getString("kategorie")),
                rs.getLong("cent"), rs.getString("beschreibung"), rs.getObject("beleg_id", UUID.class), rs.getObject("rechnung_id", UUID.class),
                rs.getObject("storno_zu", UUID.class), rs.getObject("person_id", UUID.class), rs.getString("erstellt_von"));
    }

    private static final Pattern BETRAG = Pattern.compile("(?i)(gesamtbetrag|rechnungsbetrag|endbetrag|zu zahlen|zahlbetrag|gesamt|summe|betrag)"
            + "[^\\n\\d-]{0,40}(\\d{1,3}(?:\\.\\d{3})*,\\d{2})");

    @Override
    public List<Buchhaltung.Beleg> offeneBelege() {
        return jdbc.sql("""
                        select d.id, d.titel, coalesce(d.datum, (d.erfasst_am at time zone 'Europe/Berlin')::date) as datum, d.text
                          from dokument d
                         where d.art = 'selbststaendigkeit'
                           and not exists (select 1 from buchung b where b.beleg_id = d.id)
                           and not exists (select 1 from rechnung r where r.dokument_id = d.id)
                         order by 3 desc""")
                .query((rs, i) -> new Buchhaltung.Beleg(rs.getObject("id", UUID.class), rs.getString("titel"),
                        rs.getObject("datum", LocalDate.class), betrag(rs.getString("text")))).list();
    }

    static Long betrag(String text) {
        if (text == null) return null;
        Matcher m = BETRAG.matcher(text);
        Long letzter = null;
        while (m.find()) letzter = new BigDecimal(m.group(2).replace(".", "").replace(",", ".")).movePointRight(2).longValueExact();
        return letzter;
    }

    // ---------- Einstellungen ----------

    @Override
    public Buchhaltung.Firma firma() {
        Map<String, String> w = new HashMap<>();
        jdbc.sql("select schluessel, wert from einstellung where schluessel like 'firma.%'")
                .query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2))).list().forEach(e -> w.put(e.getKey(), e.getValue()));
        var angaben = new Rechnung.Firma(w.getOrDefault("firma.name", ""), w.getOrDefault("firma.anschrift", ""),
                w.getOrDefault("firma.steuernummer", ""), w.getOrDefault("firma.email", ""), w.getOrDefault("firma.iban", ""),
                w.getOrDefault("firma.bic", ""), w.getOrDefault("firma.bank", ""), !"false".equals(w.get("firma.kleinunternehmer")));
        String inhaber = w.get("firma.inhaber");
        return new Buchhaltung.Firma(angaben, inhaber == null || inhaber.isBlank() ? null : UUID.fromString(inhaber));
    }

    @Override
    @Transactional
    public void firmaSpeichern(Buchhaltung.Firma f) {
        var a = f.angaben();
        Map<String, String> w = Map.of("firma.name", a.name(), "firma.anschrift", a.anschrift(), "firma.steuernummer", a.steuernummer(),
                "firma.email", a.email(), "firma.iban", a.iban(), "firma.bic", a.bic(), "firma.bank", a.bank(),
                "firma.kleinunternehmer", String.valueOf(a.kleinunternehmer()), "firma.inhaber", f.inhaber() == null ? "" : f.inhaber().toString());
        w.forEach((k, v) -> jdbc.sql("""
                        insert into einstellung (schluessel, wert) values (:k, :v)
                        on conflict (schluessel) do update set wert = excluded.wert, geaendert_am = now()""")
                .param("k", k).param("v", v == null ? "" : v).update());
    }

    // ---------- Gewinne (öffentliche API) ----------

    @Override
    public Map<PersonId, Long> gewinn(int jahr) {
        Map<PersonId, Long> ergebnis = new HashMap<>();
        jdbc.sql("""
                        select person_id, sum(case when art = 'EINNAHME' then cent else -cent end)
                          from buchung where extract(year from datum) = :j and person_id is not null group by person_id""")
                .param("j", jahr)
                .query((rs, i) -> Map.entry(new PersonId(rs.getObject(1, UUID.class)), rs.getLong(2))).list()
                .forEach(e -> ergebnis.put(e.getKey(), e.getValue()));
        return ergebnis;
    }
}
