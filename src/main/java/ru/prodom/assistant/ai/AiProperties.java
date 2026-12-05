package ru.prodom.assistant.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * Провайдеры моделей. Все подключаются как OpenAI-совместимые API:
 * OpenRouter/proxyapi (иностранные модели), cloud.ru GigaChat и другие российские модели с OpenAI-совместимым API.
 *
 * <pre>
 * prodom.ai:
 *   providers:
 *     openrouter: { base-url: https://openrouter.ai/api, api-key: ${OPENROUTER_KEY}, model: anthropic/claude-... }
 *     russian:    { base-url: ..., api-key: ..., model: ... }
 *   assistant-provider: openrouter
 *   verdict-provider: openrouter
 *   fallback-provider: russian
 * </pre>
 * Активные провайдеры можно переключать без передеплоя через {@link ModelSettings}.
 */
@ConfigurationProperties("prodom.ai")
public record AiProperties(Map<String, Provider> providers,
                           String assistantProvider,
                           String verdictProvider,
                           String fallbackProvider) {

    public AiProperties {
        providers = providers == null ? Map.of() : Map.copyOf(providers);
    }

    public record Provider(String baseUrl, String apiKey, String model, Double temperature) { }
}
