package ru.prodom.assistant.ai;

import java.util.UUID;

/** События модуля ИИ, на которые подписываются другие модули (например, бот). */
public final class VerdictEvents {

    private VerdictEvents() { }

    /** По клиенту появился риск потери (вердикт перешёл в AT_RISK). */
    public record RiskDetected(UUID clientId, String clientName, String verdict, String recommendation) { }
}
