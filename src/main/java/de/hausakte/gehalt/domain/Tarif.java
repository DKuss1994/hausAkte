package de.hausakte.gehalt.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Tarifregeln (MTV/LTV Sicherheitsdienstleistungen NRW, siehe docs/tarif/README.md – von Daniel bestätigt):
 * T1-Satz für „Tagschicht 1…“ und „Nachtschicht 1…“, sonst Grundsatz; Nacht 22–6 Uhr 10 % (kommt immer dazu),
 * Sonntag 50 %, Feiertag 100 % (auch 24.12./31.12. ab 14 Uhr, Oster-/Pfingstsonntag) – nur der höhere zählt;
 * Mehrarbeit ab der 241. Monatsstunde 25 %. Pausen liegen nicht im Nachtfenster.
 */
public final class Tarif {

    public static final Tarif NRW_SICHERHEIT = new Tarif(
            saetze(Map.of(LocalDate.of(2025, 4, 1), "17,30", LocalDate.of(2026, 2, 1), "17,91")),
            saetze(Map.of(LocalDate.of(2025, 4, 1), "18,85", LocalDate.of(2026, 2, 1), "19,54", LocalDate.of(2026, 5, 1), "19,51")),
            List.of("Tagschicht 1", "Nachtschicht 1"), 240 * 60);

    private final NavigableMap<LocalDate, Geldbetrag> grundsatz;
    private final NavigableMap<LocalDate, Geldbetrag> t1Satz;
    private final List<String> t1Dienste;
    private final int mehrarbeitAb;

    Tarif(NavigableMap<LocalDate, Geldbetrag> grundsatz, NavigableMap<LocalDate, Geldbetrag> t1Satz, List<String> t1Dienste,
          int mehrarbeitAb) {
        this.grundsatz = grundsatz;
        this.t1Satz = t1Satz;
        this.t1Dienste = t1Dienste;
        this.mehrarbeitAb = mehrarbeitAb;
    }

    public boolean istT1(String dienst) {
        return dienst != null && t1Dienste.stream().anyMatch(dienst::startsWith);
    }

    public Geldbetrag satz(String dienst, LocalDate datum) {
        var tabelle = istT1(dienst) ? t1Satz : grundsatz;
        var eintrag = tabelle.floorEntry(datum);
        return eintrag == null ? tabelle.firstEntry().getValue() : eintrag.getValue();
    }

    public Soll soll(List<Schichtdaten> dienste) {
        int normal = 0, t1 = 0, nacht = 0, sonntag = 0, feiertag = 0;
        BigDecimal grund = BigDecimal.ZERO, zNacht = BigDecimal.ZERO, zSonntag = BigDecimal.ZERO, zFeiertag = BigDecimal.ZERO;
        for (Schichtdaten s : dienste) {
            Geldbetrag satz = satz(s.dienst(), s.datum());
            LocalDateTime von = s.datum().atTime(s.beginn());
            LocalDateTime bis = s.ende().isAfter(s.beginn()) ? s.datum().atTime(s.ende()) : s.datum().plusDays(1).atTime(s.ende());
            int n = 0, so = 0, fe = 0;
            for (LocalDateTime m = von; m.isBefore(bis); m = m.plusMinutes(1)) {
                int stunde = m.getHour();
                if (stunde >= 22 || stunde < 6) n++;
                if (istFeiertag(m)) fe++;
                else if (m.getDayOfWeek() == DayOfWeek.SUNDAY) so++;
            }
            // Pausen liegen nicht in der Nacht; Sonn-/Feiertagsminuten höchstens die bezahlten Minuten
            n = Math.min(n, s.stundenMin());
            fe = Math.min(fe, s.stundenMin());
            so = Math.min(so, s.stundenMin() - fe);
            if (istT1(s.dienst())) t1 += s.stundenMin();
            else normal += s.stundenMin();
            nacht += n;
            sonntag += so;
            feiertag += fe;
            grund = grund.add(betrag(s.stundenMin(), satz, 100));
            zNacht = zNacht.add(betrag(n, satz, 10));
            zSonntag = zSonntag.add(betrag(so, satz, 50));
            zFeiertag = zFeiertag.add(betrag(fe, satz, 100));
        }
        int mehrarbeit = Math.max(0, normal + t1 - mehrarbeitAb);
        return new Soll(normal, t1, nacht, sonntag, feiertag, mehrarbeit, Geldbetrag.ausDezimal(grund),
                Geldbetrag.ausDezimal(zNacht), Geldbetrag.ausDezimal(zSonntag), Geldbetrag.ausDezimal(zFeiertag));
    }

    static boolean istFeiertag(LocalDateTime m) {
        MonthDay tag = MonthDay.from(m);
        if ((tag.equals(MonthDay.of(12, 24)) || tag.equals(MonthDay.of(12, 31))) && !m.toLocalTime().isBefore(LocalTime.of(14, 0))) {
            return true;
        }
        return FeiertageNrw.imJahr(m.getYear()).containsKey(m.toLocalDate());
    }

    private static BigDecimal betrag(int minuten, Geldbetrag satz, int prozent) {
        return BigDecimal.valueOf(minuten).multiply(satz.alsDezimal()).multiply(BigDecimal.valueOf(prozent))
                .divide(BigDecimal.valueOf(6000), 6, java.math.RoundingMode.HALF_UP);
    }

    private static NavigableMap<LocalDate, Geldbetrag> saetze(Map<LocalDate, String> werte) {
        var map = new TreeMap<LocalDate, Geldbetrag>();
        werte.forEach((d, s) -> map.put(d, Geldbetrag.aus(s)));
        return map;
    }
}
