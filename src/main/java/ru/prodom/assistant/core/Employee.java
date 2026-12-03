package ru.prodom.assistant.core;

import jakarta.persistence.*;
import java.util.UUID;

/** Сотрудник отдела продаж. */
@Entity
@Table(name = "employee")
public class Employee {

    @Id
    private UUID id;

    /** Идентификатор во внешней системе (например, ID пользователя Битрикс24). */
    @Column(name = "external_id", unique = true)
    private String externalId;

    @Column(nullable = false)
    private String name;

    private boolean active = true;

    protected Employee() { }

    public Employee(String externalId, String name) {
        this.id = UUID.randomUUID();
        this.externalId = externalId;
        this.name = name;
    }

    public UUID getId() { return id; }
    public String getExternalId() { return externalId; }
    public String getName() { return name; }
    public boolean isActive() { return active; }

    public void rename(String name) { this.name = name; }
    public void setActive(boolean active) { this.active = active; }
}
