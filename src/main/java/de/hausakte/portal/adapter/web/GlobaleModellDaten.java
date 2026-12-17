package de.hausakte.portal.adapter.web;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Daten, die jede Seite für Kopfzeile und Navigation braucht. */
@ControllerAdvice
class GlobaleModellDaten {

    private final de.hausakte.classification.Klaerungen klaerungen;

    GlobaleModellDaten(de.hausakte.classification.Klaerungen klaerungen) {
        this.klaerungen = klaerungen;
    }

    @ModelAttribute("offeneKlaerungen")
    int offeneKlaerungen(Authentication angemeldet) {
        return angemeldet == null ? 0 : klaerungen.anzahlOffen();
    }

    @ModelAttribute("zuBestaetigen")
    int zuBestaetigen(Authentication angemeldet) {
        return angemeldet == null ? 0 : klaerungen.anzahlZuBestaetigen();
    }

    @ModelAttribute("benutzername")
    String benutzername(Authentication angemeldet) {
        return angemeldet == null ? null : angemeldet.getName();
    }

    @ModelAttribute("istAdmin")
    boolean istAdmin(Authentication angemeldet) {
        return angemeldet != null && angemeldet.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
