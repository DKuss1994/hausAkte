package de.hausakte.archive.adapter.jdbc;

import de.hausakte.archive.DokumentId;
import de.hausakte.archive.Stapelablage;
import de.hausakte.archive.application.AblageDienst;
import de.hausakte.archive.application.DokumentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class JdbcStapelablage implements Stapelablage {

    private final DokumentRepository repository;
    private final AblageDienst ablage;

    JdbcStapelablage(DokumentRepository repository, AblageDienst ablage) {
        this.repository = repository;
        this.ablage = ablage;
    }

    @Override
    public Optional<UUID> stapelVon(DokumentId dokument) {
        return repository.stapelVon(dokument);
    }

    @Override
    public List<DokumentId> imStapel(UUID stapel) {
        return repository.imStapel(stapel);
    }

    @Override
    public boolean stapelVerarbeitet(UUID stapel) {
        return repository.stapelVerarbeitet(stapel);
    }

    @Override
    public void stapelAbschliessen(UUID stapel) {
        repository.stapelAbschliessen(stapel);
    }

    @Override
    @Transactional
    public void zusammenfuehren(List<DokumentId> dokumente) {
        ablage.zusammenfuehren(dokumente);
    }
}
