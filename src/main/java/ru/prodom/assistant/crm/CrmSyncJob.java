package ru.prodom.assistant.crm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.CrmImportService;
import ru.prodom.assistant.crm.internal.SyncStateStore;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Синхронизация CRM → ядро. Запускается по расписанию (страховка) и по вебхуку из CRM (быстрая реакция).
 * Порядок важен: сотрудники → клиенты → сделки → взаимодействия.
 * Отметка последней синхронизации хранится в БД (таблица sync_state) и переживает рестарт.
 */
@Component
public class CrmSyncJob {

    private static final Logger log = LoggerFactory.getLogger(CrmSyncJob.class);

    private static final Duration OVERLAP = Duration.ofMinutes(2);

    private final CrmPort crm;
    private final CrmImportService importer;
    private final SyncStateStore syncState;
    private final ReentrantLock lock = new ReentrantLock();

    public CrmSyncJob(CrmPort crm, CrmImportService importer, SyncStateStore syncState) {
        this.crm = crm;
        this.importer = importer;
        this.syncState = syncState;
    }

    @Scheduled(fixedDelayString = "${prodom.crm.sync-interval:PT5M}", initialDelayString = "PT30S")
    public void scheduledSync() {
        syncNow();
    }

    public void syncNow() {
        if (!lock.tryLock()) return; // синхронизация уже идёт
        try {
            Instant started = Instant.now();
            // Небольшой нахлёст против потерь событий, записанных на границе прошлой синхронизации.
            Instant since = syncState.lastSyncAt().minus(OVERLAP);
            crm.fetchEmployees().forEach(importer::upsertEmployee);
            crm.fetchClientsChangedSince(since).forEach(importer::upsertClient);
            crm.fetchDealsChangedSince(since).forEach(importer::upsertDeal);
            long added = crm.fetchInteractionsSince(since).stream().filter(importer::recordInteraction).count();
            syncState.markSynced(started);
            log.info("Синхронизация с {} завершена, новых взаимодействий: {}", crm.name(), added);
        } catch (RuntimeException e) {
            log.error("Ошибка синхронизации с {}", crm.name(), e);
        } finally {
            lock.unlock();
        }
    }
}
