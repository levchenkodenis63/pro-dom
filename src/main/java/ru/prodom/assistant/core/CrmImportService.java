package ru.prodom.assistant.core;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.prodom.assistant.core.ImportCommands.*;
import ru.prodom.assistant.core.internal.ClientRepository;
import ru.prodom.assistant.core.internal.DealRepository;
import ru.prodom.assistant.core.internal.EmployeeRepository;
import ru.prodom.assistant.core.internal.InteractionRepository;

/**
 * Единственная точка записи в ядро для внешних источников.
 * Операции идемпотентны: повторный импорт той же записи её обновляет, а не дублирует.
 */
@Service
@Transactional
public class CrmImportService {

    private final EmployeeRepository employees;
    private final ClientRepository clients;
    private final DealRepository deals;
    private final InteractionRepository interactions;
    private final ApplicationEventPublisher events;

    public CrmImportService(EmployeeRepository employees, ClientRepository clients, DealRepository deals,
                            InteractionRepository interactions, ApplicationEventPublisher events) {
        this.employees = employees;
        this.clients = clients;
        this.deals = deals;
        this.interactions = interactions;
        this.events = events;
    }

    public Employee upsertEmployee(ImportedEmployee in) {
        Employee e = employees.findByExternalId(in.externalId())
                .orElseGet(() -> employees.save(new Employee(in.externalId(), in.name())));
        e.rename(in.name());
        e.setActive(in.active());
        return e;
    }

    public Client upsertClient(ImportedClient in) {
        Client c = clients.findByExternalId(in.externalId())
                .orElseGet(() -> clients.save(new Client(in.externalId(), in.name())));
        c.update(in.name(), in.phone(), in.about(), employeeOrNull(in.managerExternalId()));
        return c;
    }

    public Deal upsertDeal(ImportedDeal in) {
        Client client = clients.findByExternalId(in.clientExternalId())
                .orElseThrow(() -> new IllegalStateException("Клиент не импортирован: " + in.clientExternalId()));
        Deal d = deals.findByExternalId(in.externalId())
                .orElseGet(() -> deals.save(new Deal(in.externalId(), client, in.stage(), in.stageChangedAt())));
        d.setTitle(in.title());
        d.setManager(employeeOrNull(in.managerExternalId()));
        d.updateDetails(in.opportunity(), in.currency(), in.beginDate(), in.closeDate(),
                in.sourceId(), in.sourceDescription(), in.comments(), in.bitrixLastActivityAt());
        DealStage previous = d.moveTo(in.stage(), in.stageChangedAt());
        if (previous != null) {
            events.publishEvent(new CoreEvents.DealStageChanged(d.getId(), client.getId(), previous, in.stage()));
        }
        return d;
    }

    /** @return {@code false}, если такое взаимодействие уже было записано. */
    public boolean recordInteraction(ImportedInteraction in) {
        if (in.externalId() != null && interactions.existsByExternalId(in.externalId())) return false;
        Client client = clients.findByExternalId(in.clientExternalId())
                .orElseThrow(() -> new IllegalStateException("Клиент не импортирован: " + in.clientExternalId()));
        Deal deal = in.dealExternalId() == null ? null : deals.findByExternalId(in.dealExternalId()).orElse(null);
        Interaction saved = interactions.save(new Interaction(in.externalId(), client, deal,
                employeeOrNull(in.employeeExternalId()), in.channel(), in.direction(), in.occurredAt(),
                in.content(), in.durationSec()));
        if (deal != null) deal.touch(in.occurredAt());
        events.publishEvent(new CoreEvents.InteractionRecorded(saved.getId(), client.getId(),
                deal == null ? null : deal.getId()));
        return true;
    }

    private Employee employeeOrNull(String externalId) {
        return externalId == null ? null : employees.findByExternalId(externalId).orElse(null);
    }
}
