package ru.prodom.assistant.crm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.CrmImportService;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Синхронизация CRM → ядро. Запускается по расписанию (страховка) и по вебхуку из CRM (быстрая реакция).
 * Порядок важен: сотрудники → клиенты → сделки → взаимодействия.
 */
@Component
public class CrmSyncJob {

    private static final Logger log = LoggerFactory.getLogger(CrmSyncJob.class);

    private final CrmPort crm;
    private final CrmImportService importer;
    private final ReentrantLock lock = new ReentrantLock();
    // TODO: хранить отметку последней синхронизации в БД (таблица sync_state), чтобы переживать рестарт.
    private final AtomicReference<Instant> lastSync = new AtomicReference<>(Instant.now().minus(Duration.ofDays(90)));

    public CrmSyncJob(CrmPort crm, CrmImportService importer) {
        this.crm = crm;
        this.importer = importer;
    }

    @Scheduled(fixedDelayString = "${prodom.crm.sync-interval:PT5M}", initialDelayString = "PT30S")
    public void scheduledSync() {
        syncNow();
    }

    public void syncNow() {
        if (!lock.tryLock()) return; // синхронизация уже идёт
        try {
            Instant started = Instant.now();
            Instant since = lastSync.get().minus(Duration.ofMinutes(2)); // небольшой нахлёст против потерь
            crm.fetchEmployees().forEach(importer::upsertEmployee);
            crm.fetchClientsChangedSince(since).forEach(importer::upsertClient);
            crm.fetchDealsChangedSince(since).forEach(importer::upsertDeal);
            long added = crm.fetchInteractionsSince(since).stream().filter(importer::recordInteraction).count();
            lastSync.set(started);
            log.info("Синхронизация с {} завершена, новых взаимодействий: {}", crm.name(), added);
        } catch (RuntimeException e) {
            log.error("Ошибка синхронизации с {}", crm.name(), e);
        } finally {
            lock.unlock();
        }
    }
}
