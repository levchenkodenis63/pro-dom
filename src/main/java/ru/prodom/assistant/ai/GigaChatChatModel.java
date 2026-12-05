package ru.prodom.assistant.ai;

import chat.giga.client.GigaChatClient;
import chat.giga.client.auth.AuthClient;
import chat.giga.client.auth.AuthClientBuilder.OAuthBuilder;
import chat.giga.model.Scope;
import chat.giga.model.completion.ChatFunction;
import chat.giga.model.completion.ChatFunctionParameters;
import chat.giga.model.completion.ChatFunctionParametersProperty;
import chat.giga.model.completion.ChatMessage;
import chat.giga.model.completion.ChatMessageRole;
import chat.giga.model.completion.ChoiceMessage;
import chat.giga.model.completion.ChoiceMessageFunctionCall;
import chat.giga.model.completion.CompletionRequest;
import chat.giga.model.completion.CompletionResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring AI {@link ChatModel} поверх официального SDK GigaChat. Нужен, потому что
 * OpenAI-совместимый эндпоинт GigaChat не поддерживает нативный function calling
 * (модель возвращает сырой XML вместо OpenAI tool_calls), а SDK — поддерживает.
 *
 * <p>Цикл вызова инструментов реализован вручную: Spring AI исполняет инструменты только
 * внутри провайдерских ChatModel (OpenAiChatModel и т.п.), а для кастомной модели — нет.
 */
public class GigaChatChatModel implements ChatModel {

    private static final Logger log = LoggerFactory.getLogger(GigaChatChatModel.class);
    private static final int MAX_TOOL_ROUNDS = 8;

    private final GigaChatClient client;
    private final String model;
    private final float temperature;
    private final ObjectMapper json = new ObjectMapper();

    public GigaChatChatModel(String authKey, String model, Double temperature, boolean trustAllSsl) {
        AuthClient auth = AuthClient.builder()
                .withOAuth(OAuthBuilder.builder()
                        .scope(Scope.GIGACHAT_API_PERS)
                        .authKey(authKey)
                        .build())
                .build();
        var builder = GigaChatClient.builder().authClient(auth);
        if (trustAllSsl) {
            builder.verifySslCerts(false);
        }
        this.client = builder.build();
        this.model = model;
        this.temperature = temperature == null ? 0.2f : temperature.floatValue();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        List<ChatMessage> messages = new ArrayList<>();
        for (Message m : prompt.getInstructions()) {
            messages.addAll(toGiga(m));
        }
        List<ChatFunction> functions = functions(prompt);
        Map<String, ToolCallback> callbacks = callbacksByName(prompt);

        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            CompletionRequest.CompletionRequestBuilder rb = CompletionRequest.builder()
                    .model(model)
                    .messages(messages)
                    .temperature(temperature);
            if (!functions.isEmpty()) {
                rb.functions(functions);
            }
            CompletionResponse resp = client.completions(rb.build());
            ChoiceMessage msg = resp.choices().get(0).message();

            if (msg.functionCall() != null) {
                ChoiceMessageFunctionCall fc = msg.functionCall();
                log.info("GigaChat вызвал инструмент {}", fc.name());
                String args = toJson(fc.arguments());
                ToolCallback cb = callbacks.get(fc.name());
                String result = cb != null ? cb.call(args) : "{\"error\":\"инструмент не найден\"}";
                messages.add(ChatMessage.builder().role(ChatMessageRole.ASSISTANT).functionCall(fc).build());
                messages.add(ChatMessage.builder().role(ChatMessageRole.FUNCTION).name(fc.name()).content(result).build());
                continue;
            }

            String content = msg.content() == null ? "" : msg.content();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""))));
    }

    private List<ChatMessage> toGiga(Message m) {
        return switch (m.getMessageType()) {
            case SYSTEM -> List.of(ChatMessage.builder().role(ChatMessageRole.SYSTEM).content(m.getText()).build());
            case USER -> List.of(ChatMessage.builder().role(ChatMessageRole.USER).content(m.getText()).build());
            case ASSISTANT -> List.of(ChatMessage.builder().role(ChatMessageRole.ASSISTANT).content(m.getText()).build());
            case TOOL -> List.of();
        };
    }

    private Map<String, ToolCallback> callbacksByName(Prompt prompt) {
        if (!(prompt.getOptions() instanceof ToolCallingChatOptions opts)) {
            return Map.of();
        }
        List<ToolCallback> callbacks = opts.getToolCallbacks();
        if (callbacks == null || callbacks.isEmpty()) {
            return Map.of();
        }
        Map<String, ToolCallback> map = new HashMap<>();
        for (ToolCallback cb : callbacks) {
            map.put(cb.getToolDefinition().name(), cb);
        }
        return map;
    }

    private List<ChatFunction> functions(Prompt prompt) {
        if (!(prompt.getOptions() instanceof ToolCallingChatOptions opts)) {
            return List.of();
        }
        List<ToolCallback> callbacks = opts.getToolCallbacks();
        if (callbacks == null || callbacks.isEmpty()) {
            return List.of();
        }
        List<ChatFunction> out = new ArrayList<>();
        for (ToolCallback cb : callbacks) {
            var def = cb.getToolDefinition();
            out.add(ChatFunction.builder()
                    .name(def.name())
                    .description(def.description())
                    .parameters(parameters(def.inputSchema()))
                    .build());
        }
        return out;
    }

    /** JSON-schema инструмента (Spring AI) → параметры функции GigaChat. */
    private ChatFunctionParameters parameters(String inputSchema) {
        ChatFunctionParameters.ChatFunctionParametersBuilder b = ChatFunctionParameters.builder().type("object");
        try {
            JsonNode schema = json.readTree(inputSchema);
            JsonNode props = schema.get("properties");
            if (props != null && props.isObject()) {
                var it = props.fields();
                while (it.hasNext()) {
                    var e = it.next();
                    JsonNode p = e.getValue();
                    b.property(e.getKey(), ChatFunctionParametersProperty.builder()
                            .type(p.path("type").asText("string"))
                            .description(p.path("description").asText(""))
                            .build());
                }
            }
            JsonNode req = schema.get("required");
            if (req != null && req.isArray()) {
                List<String> required = new ArrayList<>();
                req.forEach(n -> required.add(n.asText()));
                b.required(required);
            }
        } catch (Exception ignore) {
            // оставляем пустой object-параметр
        }
        return b.build();
    }

    private String toJson(Map<String, Object> arguments) {
        try {
            return json.writeValueAsString(arguments);
        } catch (Exception e) {
            return "{}";
        }
    }
}
