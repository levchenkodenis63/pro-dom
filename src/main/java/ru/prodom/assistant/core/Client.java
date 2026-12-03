package ru.prodom.assistant.core;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Клиент (контакт). Короткое описание запроса — «дом 140 м², газобетон, ипотека». */
@Entity
@Table(name = "client")
public class Client {

    @Id
    private UUID id;

    @Column(name = "external_id", unique = true)
    private String externalId;

    @Column(nullable = false)
    private String name;

    private String phone;

    /** Короткое описание запроса клиента. */
    private String about;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private Employee manager;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Client() { }

    public Client(String externalId, String name) {
        this.id = UUID.randomUUID();
        this.externalId = externalId;
        this.name = name;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getExternalId() { return externalId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getAbout() { return about; }
    public Employee getManager() { return manager; }
    public Instant getCreatedAt() { return createdAt; }

    public void update(String name, String phone, String about, Employee manager) {
        this.name = name;
        this.phone = phone;
        this.about = about;
        this.manager = manager;
    }
}
