package de.hausakte.dienstplan.domain;

import java.time.DayOfWeek;
import java.util.Optional;

public enum Wochentag {
    MO("Mo", DayOfWeek.MONDAY), DI("Di", DayOfWeek.TUESDAY), MI("Mi", DayOfWeek.WEDNESDAY), DO("Do", DayOfWeek.THURSDAY),
    FR("Fr", DayOfWeek.FRIDAY), SA("Sa", DayOfWeek.SATURDAY), SO("So", DayOfWeek.SUNDAY);

    private final String kurz;
    private final DayOfWeek tag;

    Wochentag(String kurz, DayOfWeek tag) {
        this.kurz = kurz;
        this.tag = tag;
    }

    public static Optional<Wochentag> aus(String text) {
        String t = text.strip().replaceAll("[^A-Za-z]", "");
        for (Wochentag w : values()) {
            if (w.kurz.equalsIgnoreCase(t)) return Optional.of(w);
        }
        return Optional.empty();
    }

    public static Wochentag von(DayOfWeek tag) {
        for (Wochentag w : values()) if (w.tag == tag) return w;
        throw new IllegalArgumentException(tag.toString());
    }

    public String kurz() {
        return kurz;
    }

    public DayOfWeek tag() {
        return tag;
    }
}
