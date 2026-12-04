package ru.prodom.assistant.ai.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.prodom.assistant.ai.ClientStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ClientVerdictRepository extends JpaRepository<ClientVerdict, UUID> {

    List<ClientVerdict> findByStatus(ClientStatus status);

    /** Атомарный upsert: события по одному клиенту приходят асинхронно и параллельно, поэтому конкурируем за строку. */
    @Modifying
    @Query(value = """
            insert into client_verdict (client_id, status, verdict, recommendation, updated_at)
            values (:clientId, :status, :verdict, :recommendation, :updatedAt)
            on conflict (client_id) do update set
                status = excluded.status,
                verdict = excluded.verdict,
                recommendation = excluded.recommendation,
                updated_at = excluded.updated_at
            """, nativeQuery = true)
    void upsert(@Param("clientId") UUID clientId,
                @Param("status") String status,
                @Param("verdict") String verdict,
                @Param("recommendation") String recommendation,
                @Param("updatedAt") Instant updatedAt);
}
