package ru.prodom.assistant.core.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.prodom.assistant.core.Interaction;

import java.util.List;
import java.util.UUID;

public interface InteractionRepository extends JpaRepository<Interaction, UUID> {

    boolean existsByExternalId(String externalId);

    /** Последние взаимодействия клиента (для хронологии берём с запасом и разворачиваем). */
    List<Interaction> findTop100ByClientIdOrderByOccurredAtDesc(UUID clientId);
}
