package ru.prodom.assistant.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Собирает {@link ChatClient} для нужного провайдера и вызывает модель с переходом на запасную при сбое.
 * Переход на запасную модель — штатный режим, а не ошибка системы.
 */
@Component
public class ModelRouter {

    private static final Logger log = LoggerFactory.getLogger(ModelRouter.class);

    private final AiProperties props;
    private final ModelSettings settings;
    private final GigaChatTokenService gigaChat;
    private final Map<String, ChatClient> clients = new ConcurrentHashMap<>();

    public ModelRouter(AiProperties props, ModelSettings settings, GigaChatTokenService gigaChat) {
        this.props = props;
        this.settings = settings;
        this.gigaChat = gigaChat;
    }

    public <T> T call(Purpose purpose, Function<ChatClient, T> request) {
        String primary = settings.providerFor(purpose);
        try {
            return request.apply(client(primary));
        } catch (RuntimeException e) {
            String fallback = settings.fallbackProvider();
            if (fallback == null || fallback.equals(primary)) throw e;
            log.warn("Модель {} недоступна ({}), переключаюсь на {}", primary, e.getMessage(), fallback);
            return request.apply(client(fallback));
        }
    }

    private ChatClient client(String providerName) {
        AiProperties.Provider p = props.providers().get(providerName);
        if (p == null) throw new IllegalStateException("Провайдер модели не настроен: " + providerName);
        boolean gigachat = p.authorizationKey() != null && !p.authorizationKey().isBlank();
        String apiKey = gigachat ? gigaChat.token(p.authorizationKey()) : p.apiKey();
        // Для GigaChat ключ — свежий access token: кэш по токену, чтобы пересобрать клиента при обновлении.
        String cacheKey = gigachat ? providerName + "#" + apiKey : providerName;
        return clients.computeIfAbsent(cacheKey, name -> build(p, apiKey));
    }

    private ChatClient build(AiProperties.Provider p, String apiKey) {
        boolean gigachat = p.authorizationKey() != null && !p.authorizationKey().isBlank();
        OpenAiApi.Builder apiBuilder = OpenAiApi.builder().baseUrl(p.baseUrl()).apiKey(apiKey);
        if (gigachat) {
            apiBuilder = apiBuilder.restClientBuilder(GigaChatHttp.builder(props.trustAllSsl()));
        }
        OpenAiApi api = apiBuilder.build();
        OpenAiChatModel model = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(p.model())
                        .temperature(p.temperature() == null ? 0.2 : p.temperature())
                        .build())
                .build();
        return ChatClient.create(model);
    }
}
