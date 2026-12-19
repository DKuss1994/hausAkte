package de.hausakte.capture.adapter.web;

import de.hausakte.capture.Erfassung;
import de.hausakte.capture.application.Eingang;
import de.hausakte.capture.application.ErfassungsDienst;
import de.hausakte.identity.PersonId;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.Optional;
import java.util.UUID;

@Component
class ErfassungsSchnittstelle implements Erfassung {

    private final ErfassungsDienst dienst;

    ErfassungsSchnittstelle(ErfassungsDienst dienst) {
        this.dienst = dienst;
    }

    @Override
    public Optional<UUID> uebernehmen(String dateiname, byte[] inhalt, Optional<PersonId> person, String benutzer) {
        return dienst.erfasse(new Eingang(dateiname, new ByteArrayInputStream(inhalt), person, true, benutzer, null, 0)).stream()
                .flatMap(e -> e.dokument().stream()).findFirst().map(d -> d.wert());
    }
}
