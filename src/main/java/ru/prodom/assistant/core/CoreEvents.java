package ru.prodom.assistant.core;

import java.util.UUID;

/**
 * События ядра. Новые функции подписываются на них через {@code @ApplicationModuleListener}
 * и не трогают существующий код. Spring Modulith хранит события в журнале, поэтому они не теряются при сбое.
 */
public final class CoreEvents {

    private CoreEvents() { }

    /** Записано новое взаимодействие с клиентом (сообщение, звонок, встреча). */
    public record InteractionRecorded(UUID interactionId, UUID clientId, UUID dealId) { }

    /** Сделка перешла на другой этап. */
    public record DealStageChanged(UUID dealId, UUID clientId, DealStage from, DealStage to) { }

    /** Сделка стоит без движения дольше нормы этапа. */
    public record DealStalled(UUID dealId, UUID clientId, long idleDays) { }
}
