package ru.prodom.assistant.crm.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Единственная строка таблицы {@code sync_state}: когда в последний раз успешно завершилась
 * синхронизация с CRM. Хранится в БД, чтобы после рестарта не перечитывать историю заново.
 */
@Entity
@Table(name = "sync_state")
public class SyncState {

    private static final int SINGLE_ROW = 1;

    @Id
    private Integer id = SINGLE_ROW;

    @Column(name = "last_sync_at", nullable = false)
    private Instant lastSyncAt;

    protected SyncState() { }

    public SyncState(Instant lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }

    public Instant getLastSyncAt() { return lastSyncAt; }

    public void setLastSyncAt(Instant lastSyncAt) { this.lastSyncAt = lastSyncAt; }
}
