package ru.prodom.assistant.core.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.prodom.assistant.core.Deal;
import ru.prodom.assistant.core.DealStage;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DealRepository extends JpaRepository<Deal, UUID> {

    Optional<Deal> findByExternalId(String externalId);

    List<Deal> findByStageIn(Collection<DealStage> stages);

    Optional<Deal> findFirstByClientIdOrderByStageChangedAtDesc(UUID clientId);

    List<Deal> findByManagerId(UUID managerId);
}
