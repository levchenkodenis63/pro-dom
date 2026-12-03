package ru.prodom.assistant.ai.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.prodom.assistant.ai.ClientStatus;

import java.util.List;
import java.util.UUID;

public interface ClientVerdictRepository extends JpaRepository<ClientVerdict, UUID> {

    List<ClientVerdict> findByStatus(ClientStatus status);
}
