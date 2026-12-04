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

    /** Сумма сделки (OPPORTUNITY). */
    @Column(name = "opportunity")
    private Double opportunity;

    /** Валюта (CURRENCY_ID), например RUB. */
    @Column(name = "currency")
    private String currency;

    /** Дата начала (BEGINDATE). */
    @Column(name = "begin_date")
    private Instant beginDate;

    /** Дата завершения (CLOSEDATE). */
    @Column(name = "close_date")
    private Instant closeDate;

    /** Источник (SOURCE_ID). */
    @Column(name = "source_id")
    private String sourceId;

    /** Дополнительно об источнике (SOURCE_DESCRIPTION). */
    @Column(name = "source_description")
    private String sourceDescription;

    /** Комментарий менеджера (COMMENTS). */
    @Column(name = "comments", columnDefinition = "text")
    private String comments;

    /** Последняя активность по версии Битрикса (LAST_ACTIVITY_TIME). */
    @Column(name = "bitrix_last_activity_at")
    private Instant bitrixLastActivityAt;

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
    public Double getOpportunity() { return opportunity; }
    public String getCurrency() { return currency; }
    public Instant getBeginDate() { return beginDate; }
    public Instant getCloseDate() { return closeDate; }
    public String getSourceId() { return sourceId; }
    public String getSourceDescription() { return sourceDescription; }
    public String getComments() { return comments; }
    public Instant getBitrixLastActivityAt() { return bitrixLastActivityAt; }

    public void setTitle(String title) { this.title = title; }
    public void setManager(Employee manager) { this.manager = manager; }

    /** Обновить детальные поля сделки (пришли из источника). {@code null} — поле отсутствует/пустое. */
    public void updateDetails(Double opportunity, String currency, Instant beginDate, Instant closeDate,
                              String sourceId, String sourceDescription, String comments,
                              Instant bitrixLastActivityAt) {
        this.opportunity = opportunity;
        this.currency = currency;
        this.beginDate = beginDate;
        this.closeDate = closeDate;
        this.sourceId = sourceId;
        this.sourceDescription = sourceDescription;
        this.comments = comments;
        this.bitrixLastActivityAt = bitrixLastActivityAt;
    }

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
