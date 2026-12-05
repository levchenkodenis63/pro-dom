package ru.prodom.assistant.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * Провайдеры моделей. Все подключаются как OpenAI-совместимые API:
 * OpenRouter (иностранные модели), российские модели с OpenAI-совместимым API и т.д.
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
                           String fallbackProvider,
                           String gigachatTokenUrl,
                           Boolean trustAllSsl) {

    public AiProperties {
        providers = providers == null ? Map.of() : Map.copyOf(providers);
        gigachatTokenUrl = (gigachatTokenUrl == null || gigachatTokenUrl.isBlank())
                ? "https://ngw.devices.sberbank.ru:9443/api/v2/oauth" : gigachatTokenUrl;
        trustAllSsl = Boolean.TRUE.equals(trustAllSsl);
    }

    /**
     * @param authorizationKey для GigaChat: base64(client_id:client_secret), по нему получаем короткоживущий access token.
     *                          Если задан — провайдер работает через OAuth GigaChat, а не статический api-key.
     */
    public record Provider(String baseUrl, String apiKey, String model, Double temperature, String authorizationKey) { }
}
