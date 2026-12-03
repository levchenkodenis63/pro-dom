package ru.prodom.assistant.core.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.prodom.assistant.core.Client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByExternalId(String externalId);

    List<Client> findByNameIgnoreCase(String name);

    List<Client> findTop10ByNameContainingIgnoreCase(String part);
}
