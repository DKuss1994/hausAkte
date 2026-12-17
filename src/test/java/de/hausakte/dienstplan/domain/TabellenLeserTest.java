package de.hausakte.dienstplan.domain;

import de.hausakte.processing.Wort;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TabellenLeserTest {

    static final Dienstnamen NAMEN = new Dienstnamen(List.of("NORD Leitstelle", "NORD Leitstelle 2025", "Nachtschicht 1",
            "Tagschicht 2 Spät", "Freiwunsch - gesamt"));

    static List<Wort> mitKonfidenz(double konfidenz, List<Wort> woerter) {
        return woerter.stream().map(w -> new Wort(w.text(), konfidenz, w.links(), w.oben(), w.breite(), w.hoehe(), w.block(),
                w.absatz(), w.zeile())).toList();
    }

    /** Baut eine OCR-Zeile: Paare aus x-Position und Text, alle mit Konfidenz 95. */
    static List<Wort> zeile(int y, Object... xUndText) {
        var woerter = new ArrayList<Wort>();
        for (int i = 0; i < xUndText.length; i += 2) {
            String text = (String) xUndText[i + 1];
            woerter.add(new Wort(text, 95, (Integer) xUndText[i], y, 18 * text.length(), 36, 1, 1, y));
        }
        return woerter;
    }

    static List<Wort> alle(List<List<Wort>> zeilen) {
        return zeilen.stream().flatMap(List::stream).toList();
    }

    final List<Wort> kopf = alle(List.of(
            zeile(100, 150, "Dienstplanauskunft", 520, "für", 600, "Mustermann,", 700, "Daniel", 820, "[999]"),
            zeile(170, 150, "Datum", 450, "Von", 520, "-", 560, "Bis", 900, "Std.", 1100, "Auftrag", 2100, "Tätigkeit")));
    final List<Wort> fuss = zeile(2000, 150, "Gesamtzeit:", 900, "126.45");

    @Test
    void zweizeiliger_dienst_mit_taetigkeit_wie_im_dezember() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "04.12", 320, "Fr", 450, "19:00", 560, "-", 600, "06:30", 900, "10:30",
                1100, "NORD", 1220, "Leitstelle", 2100, "NSL"));
        woerter.addAll(zeile(340, 1100, "\\", 1130, "Nachtschicht", 1380, "1"));
        woerter.addAll(fuss);

        var tabelle = TabellenLeser.lies(1, woerter, NAMEN);

        assertThat(tabelle.zeilen()).singleElement().satisfies(z -> {
            assertThat(z.tagMonat()).isEqualTo(MonthDay.of(12, 4));
            assertThat(z.wochentag()).isEqualTo(Wochentag.FR);
            assertThat(z.art()).isEqualTo(ZeilenArt.DIENST);
            assertThat(z.beginn()).isEqualTo(LocalTime.of(19, 0));
            assertThat(z.ende()).isEqualTo(LocalTime.of(6, 30));
            assertThat(z.stundenMin()).isEqualTo(630);
            assertThat(z.auftrag()).isEqualTo("NORD Leitstelle");
            assertThat(z.taetigkeit()).isEqualTo("NSL");
            assertThat(z.dienst()).isEqualTo("Nachtschicht 1");
            assertThat(z.unsicher()).isEmpty();
        });
    }

    @Test
    void einzeiliger_dienst_wie_im_februar() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "01.02", 320, "So", 450, "0500-1430", 900, "0930",
                1100, "NORD", 1220, "Leitstelle", 1420, "2025", 1520, "\\", 1550, "Tagschicht", 1800, "2", 1840, "Früh"));

        var z = TabellenLeser.lies(1, woerter, NAMEN).zeilen().getFirst();
        assertThat(z.beginn()).isEqualTo(LocalTime.of(5, 0));
        assertThat(z.ende()).isEqualTo(LocalTime.of(14, 30));
        assertThat(z.stundenMin()).isEqualTo(570);
        assertThat(z.auftrag()).isEqualTo("NORD Leitstelle 2025");
        assertThat(z.dienst()).isEqualTo("Tagschicht 2 Früh");
        assertThat(z.taetigkeit()).isNull();
    }

    @Test
    void ganztaegiger_eintrag_mit_bemerkung_darunter() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "07.12", 320, "Mo", 450, "00:00", 560, "-", 600, "00:00", 1100, "Freiwunsch", 1350, "-", 1390, "gesamt"));
        woerter.addAll(zeile(340, 1100, "früh", 1200, "geht"));

        var z = TabellenLeser.lies(1, woerter, NAMEN).zeilen().getFirst();
        assertThat(z.art()).isEqualTo(ZeilenArt.GANZTAGS);
        assertThat(z.dienst()).isEqualTo("Freiwunsch - gesamt");
        assertThat(z.bemerkung()).isEqualTo("früh geht");
        assertThat(z.beginn()).isNull();
        assertThat(z.stundenMin()).isNull();
    }

    @Test
    void leere_tage_erzeugen_keine_zeile_werden_aber_als_gesehen_gemerkt() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "01.12", 320, "Di"));
        woerter.addAll(zeile(340, 150, "02.12", 320, "Mi"));
        woerter.addAll(fuss);

        var tabelle = TabellenLeser.lies(1, woerter, NAMEN);
        assertThat(tabelle.zeilen()).isEmpty();
        assertThat(tabelle.datumszeilen()).containsExactly(MonthDay.of(12, 1), MonthDay.of(12, 2));
    }

    @Test
    void kopf_und_fusszeilen_sind_keine_eintraege() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "04.12", 320, "Fr", 450, "19:00-06:30", 900, "10:30", 1100, "Dienst"));
        woerter.addAll(fuss);
        woerter.addAll(zeile(2100, 150, "16.11.2026", 400, "11:38:15", 600, "-", 650, "Pascal", 800, "Held"));

        assertThat(TabellenLeser.lies(1, woerter, NAMEN).zeilen()).hasSize(1);
    }

    @Test
    void merkt_sich_die_zellbereiche_zum_nachlesen() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "04.12", 320, "Fr", 450, "19:00", 560, "-", 600, "06:30", 900, "10:30", 1100, "NORD"));

        var zellen = TabellenLeser.lies(3, woerter, NAMEN).zeilen().getFirst().zellen();
        assertThat(zellen.seite()).isEqualTo(3);
        assertThat(zellen.zeit().links()).isEqualTo(450);
        assertThat(zellen.zeit().links() + zellen.zeit().breite()).isEqualTo(600 + 18 * 5);
        assertThat(zellen.stunden().links()).isEqualTo(900);
        assertThat(zellen.zeile().oben()).isEqualTo(300);
    }

    @Test
    void unsichere_oder_unlesbare_werte_werden_markiert() {
        var woerter = new ArrayList<>(kopf);
        var zeile = new ArrayList<>(zeile(300, 150, "05.12", 320, "Sa", 450, "48:00-06:00", 900, "11:00", 1100, "NORD"));
        woerter.addAll(zeile);
        var unsicher = new ArrayList<>(zeile(400, 150, "08.12", 320, "Di", 450, "14:30-00:00", 1100, "NORD"));
        unsicher.add(new Wort("09:00", 41, 900, 400, 90, 36, 1, 1, 400)); // geringe Konfidenz
        woerter.addAll(unsicher);

        var zeilen = TabellenLeser.lies(1, woerter, NAMEN).zeilen();
        assertThat(zeilen.get(0).unsicher()).contains(Feld.ZEIT);
        assertThat(zeilen.get(1).unsicher()).containsExactly(Feld.STUNDEN);
    }

    @Test
    void auftrag_knapp_ueber_dem_datum_gehoert_zur_naechsten_zeile() {
        // Im Original ist die Zelle zweizeilig: „NORD Leitstelle“ oben, „\ Nachtschicht 1“ unten, Datum in der Mitte
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "05.12", 320, "Sa", 450, "00:00", 560, "-", 600, "00:00", 1100, "Urlaub"));
        woerter.addAll(zeile(345, 1100, "NORD", 1220, "Leitstelle", 2100, "NSL"));
        woerter.addAll(zeile(362, 150, "06.12", 320, "So", 450, "18:00-06:00", 900, "12:00", 1100, "\\Nachtschicht", 1400, "1"));

        var zeilen = TabellenLeser.lies(1, woerter, NAMEN).zeilen();
        assertThat(zeilen.get(0).bemerkung()).isNull();
        assertThat(zeilen.get(1).auftrag()).isEqualTo("NORD Leitstelle");
        assertThat(zeilen.get(1).taetigkeit()).isEqualTo("NSL");
        assertThat(zeilen.get(1).dienst()).isEqualTo("Nachtschicht 1");
    }

    @Test
    void rauschen_aus_schattierung_und_linien_wird_ignoriert() {
        var woerter = new ArrayList<>(kopf);
        var leer = new ArrayList<>(zeile(300, 150, "01.12.", 320, "Di"));
        leer.addAll(mitKonfidenz(25, zeile(300, 1100, "a", 1150, "a", 1200, "an", 1300, "m")));
        woerter.addAll(leer);
        var dienst = new ArrayList<>(zeile(360, 150, "10.12", 320, "Do", 450, "14:30-00:00", 900, "09:00", 1100, "\\", 1130, "Tagschicht", 1380, "2", 1420, "Spät"));
        dienst.addAll(mitKonfidenz(30, zeile(360, 1600, "ee", 1700, "ae", 1800, "___")));
        woerter.addAll(dienst);

        var zeilen = TabellenLeser.lies(1, woerter, NAMEN).zeilen();
        assertThat(zeilen).singleElement().satisfies(z -> {
            assertThat(z.dienst()).isEqualTo("Tagschicht 2 Spät");
            assertThat(z.bemerkung()).isNull();
        });
    }

    @Test
    void verlesenes_datum_mit_wochentag_ist_trotzdem_eine_datumszeile() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "07.12", 320, "Mo", 450, "00:00-00:00", 1100, "Freiwunsch", 1350, "-", 1390, "gesamt"));
        woerter.addAll(zeile(360, 150, "60312.", 320, "Di", 450, "14:30-00:00", 900, "09:00", 1100, "\\Tagschicht", 1400, "2", 1440, "Spät"));

        var tabelle = TabellenLeser.lies(1, woerter, NAMEN);
        assertThat(tabelle.zeilen()).hasSize(2);
        assertThat(tabelle.zeilen().get(0).dienst()).isEqualTo("Freiwunsch - gesamt");
        assertThat(tabelle.zeilen().get(1).tagMonat()).isNull();
        assertThat(tabelle.zeilen().get(1).unsicher()).contains(Feld.DATUM);
        assertThat(tabelle.datumszeilen()).containsExactly(MonthDay.of(12, 7), null);
    }

    @Test
    void bemerkung_unter_der_zeile_gehoert_zur_zeile_darueber_auch_wenn_die_naechste_nah_ist() {
        var woerter = new ArrayList<>(kopf);
        woerter.addAll(zeile(300, 150, "07.12", 320, "Mo", 450, "00:00-00:00", 1100, "Freiwunsch", 1350, "-", 1390, "gesamt"));
        woerter.addAll(zeile(368, 1100, "früh", 1200, "geht"));
        woerter.addAll(zeile(384, 150, "08.12", 320, "Di", 450, "14:30-00:00", 900, "09:00", 1100, "\\Tagschicht", 1400, "2", 1440, "Spät"));

        var zeilen = TabellenLeser.lies(1, woerter, NAMEN).zeilen();
        assertThat(zeilen.get(0).bemerkung()).isEqualTo("früh geht");
        assertThat(zeilen.get(1).bemerkung()).isNull();
    }
}
