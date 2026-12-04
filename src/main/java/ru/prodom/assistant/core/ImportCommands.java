package ru.prodom.assistant.core;

import java.time.Instant;

/**
 * Данные, которые источник (адаптер CRM или канала) передаёт в ядро.
 * Все ссылки — внешние идентификаторы источника; ядро само сопоставляет их со своими записями.
 */
public final class ImportCommands {

    private ImportCommands() { }

    public record ImportedEmployee(String externalId, String name, boolean active) { }

    public record ImportedClient(String externalId, String name, String phone, String about,
                                 String managerExternalId) { }

    public record ImportedDeal(String externalId, String clientExternalId, String managerExternalId,
                               String title, DealStage stage, Instant stageChangedAt,
                               Double opportunity, String currency, Instant beginDate, Instant closeDate,
                               String sourceId, String sourceDescription, String comments,
                               Instant bitrixLastActivityAt) { }

    public record ImportedInteraction(String externalId, String clientExternalId, String dealExternalId,
                                      String employeeExternalId, Channel channel, Direction direction,
                                      Instant occurredAt, String content, Integer durationSec) { }
}
