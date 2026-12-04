package ru.prodom.assistant.crm.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Чтение и запись отметки последней синхронизации в таблице {@code sync_state} (одна строка).
 * Методы транзакционные, поэтому отметку можно обновлять из {@link ru.prodom.assistant.crm.CrmSyncJob}
 * без длинных транзакций на время сетевых вызовов CRM.
 */
@Service
public class SyncStateStore {

    private static final int SINGLE_ROW = 1;
    private static final Duration INITIAL_WINDOW = Duration.ofDays(90);

    private final SyncStateRepository repo;

    public SyncStateStore(SyncStateRepository repo) {
        this.repo = repo;
    }

    /**
     * Последняя отметка синхронизации. Строку создаёт миграция V3; если её вдруг нет —
     * берём окно 90 дней, как было до переноса отметки в БД.
     */
    @Transactional(readOnly = true)
    public Instant lastSyncAt() {
        return repo.findById(SINGLE_ROW)
                .map(SyncState::getLastSyncAt)
                .orElseGet(() -> Instant.now().minus(INITIAL_WINDOW));
    }

    @Transactional
    public void markSynced(Instant at) {
        SyncState state = repo.findById(SINGLE_ROW).orElseGet(() -> new SyncState(at));
        state.setLastSyncAt(at);
        repo.save(state);
    }
}
