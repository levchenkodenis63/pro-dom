package ru.prodom.assistant.core;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Сделка. Важно для ИИ: этап, когда он сменился и когда было последнее действие. */
@Entity
@Table(name = "deal")
public class Deal {

    @Id
    private UUID id;

    @Column(name = "external_id", unique = true)
    private String externalId;

    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private Employee manager;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DealStage stage;

    @Column(name = "stage_changed_at", nullable = false)
    private Instant stageChangedAt;

    @Column(name = "last_activity_at")
    private Instant lastActivityAt;

    /** Когда ядро сообщило, что сделка зависла. Сбрасывается при любом движении по сделке. */
    @Column(name = "stall_reported_at")
    private Instant stallReportedAt;

    protected Deal() { }

    /** @param stageChangedAt когда сделка попала на этап по данным источника; {@code null} — сейчас. */
    public Deal(String externalId, Client client, DealStage stage, Instant stageChangedAt) {
        this.id = UUID.randomUUID();
        this.externalId = externalId;
        this.client = client;
        this.stage = stage;
        this.stageChangedAt = stageChangedAt != null ? stageChangedAt : Instant.now();
    }

    public UUID getId() { return id; }
    public String getExternalId() { return externalId; }
    public String getTitle() { return title; }
    public Client getClient() { return client; }
    public Employee getManager() { return manager; }
    public DealStage getStage() { return stage; }
    public Instant getStageChangedAt() { return stageChangedAt; }
    public Instant getLastActivityAt() { return lastActivityAt; }

    public void setTitle(String title) { this.title = title; }
    public void setManager(Employee manager) { this.manager = manager; }

    /** @return предыдущий этап, если он изменился, иначе {@code null}. */
    public DealStage moveTo(DealStage newStage, Instant at) {
        if (newStage == stage) return null;
        DealStage previous = stage;
        stage = newStage;
        stageChangedAt = at != null ? at : Instant.now();
        stallReportedAt = null;
        return previous;
    }

    public void touch(Instant at) {
        if (at == null) return;
        if (lastActivityAt == null || at.isAfter(lastActivityAt)) {
            lastActivityAt = at;
            stallReportedAt = null;
        }
    }

    /** О зависании уже сообщали и с тех пор по сделке ничего не происходило. */
    public boolean isStallReported() { return stallReportedAt != null; }

    public void markStallReported(Instant at) { this.stallReportedAt = at; }

    /** Сколько дней сделка без движения: с последнего действия или смены этапа. */
    public long idleDays(Instant now) {
        Instant last = lastActivityAt != null && lastActivityAt.isAfter(stageChangedAt) ? lastActivityAt : stageChangedAt;
        return Duration.between(last, now).toDays();
    }
}
