package ru.prodom.assistant.core;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Любое взаимодействие с клиентом: звонок (с расшифровкой), сообщение в мессенджере, встреча, заметка.
 * Из них строится хронология клиента.
 */
@Entity
@Table(name = "interaction")
public class Interaction {

    @Id
    private UUID id;

    @Column(name = "external_id", unique = true)
    private String externalId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deal_id")
    private Deal deal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Direction direction;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Текст сообщения или расшифровка звонка. */
    @Column(columnDefinition = "text")
    private String content;

    @Column(name = "duration_sec")
    private Integer durationSec;

    protected Interaction() { }

    public Interaction(String externalId, Client client, Deal deal, Employee employee, Channel channel,
                       Direction direction, Instant occurredAt, String content, Integer durationSec) {
        this.id = UUID.randomUUID();
        this.externalId = externalId;
        this.client = client;
        this.deal = deal;
        this.employee = employee;
        this.channel = channel;
        this.direction = direction;
        this.occurredAt = occurredAt;
        this.content = content;
        this.durationSec = durationSec;
    }

    public UUID getId() { return id; }
    public String getExternalId() { return externalId; }
    public Client getClient() { return client; }
    public Deal getDeal() { return deal; }
    public Employee getEmployee() { return employee; }
    public Channel getChannel() { return channel; }
    public Direction getDirection() { return direction; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getContent() { return content; }
    public Integer getDurationSec() { return durationSec; }
}
