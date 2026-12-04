package ru.prodom.assistant.core;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Модели только для чтения, которые ядро отдаёт ИИ и интерфейсам. */
public final class SalesViews {

    private SalesViews() { }

    public record ClientSummary(UUID id, String name, String phone, String about, String managerName,
                                String stage, long idleDays) { }

    public record TimelineEntry(Instant at, Channel channel, Direction direction, String employeeName,
                                String content, Integer durationSec) { }

    /** Детали текущей сделки клиента (для карточки и ассистента). */
    public record DealView(UUID id, String title, String stage, Double opportunity, String currency,
                           Instant beginDate, Instant closeDate, String sourceId, String sourceDescription,
                           String comments) { }

    public record ClientCard(ClientSummary client, String phone, DealView deal, List<TimelineEntry> timeline) { }

    public record StalledDeal(UUID dealId, UUID clientId, String clientName, String managerName, String stage,
                              long idleDays, int normDays) { }

    /** avgFirstResponseMinutes — TODO: считать по первым входящему и исходящему взаимодействиям сделки. */
    public record ManagerStats(UUID employeeId, String name, int openDeals, int stalledDeals,
                               Double avgFirstResponseMinutes, double contractShare) { }

    public record SalesSummary(int openDeals, int stalledDeals, Map<String, Long> openDealsByStage,
                               List<ManagerStats> managers) { }

    public enum PersonKind { CLIENT, EMPLOYEE }

    /** Имена людей, известные системе. Нужны модулю ИИ для обезличивания. */
    public record PersonName(UUID id, String name, PersonKind kind) { }
}
