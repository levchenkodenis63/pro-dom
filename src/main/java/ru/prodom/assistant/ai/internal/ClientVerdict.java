package ru.prodom.assistant.ai.internal;

import jakarta.persistence.*;
import ru.prodom.assistant.ai.ClientStatus;

import java.time.Instant;
import java.util.UUID;

/** Последний вердикт ИИ по клиенту. Хранится, чтобы карточки открывались мгновенно, без вызова модели. */
@Entity
@Table(name = "client_verdict")
public class ClientVerdict {

    @Id
    @Column(name = "client_id")
    private UUID clientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClientStatus status;

    @Column(columnDefinition = "text")
    private String verdict;

    @Column(columnDefinition = "text")
    private String recommendation;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ClientVerdict() { }

    public ClientVerdict(UUID clientId) {
        this.clientId = clientId;
    }

    public void update(ClientStatus status, String verdict, String recommendation) {
        this.status = status;
        this.verdict = verdict;
        this.recommendation = recommendation;
        this.updatedAt = Instant.now();
    }

    public UUID getClientId() { return clientId; }
    public ClientStatus getStatus() { return status; }
    public String getVerdict() { return verdict; }
    public String getRecommendation() { return recommendation; }
    public Instant getUpdatedAt() { return updatedAt; }
}
