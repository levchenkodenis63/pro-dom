package ru.prodom.assistant.bot;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Минимальный клиент Telegram Bot API (long polling). Если бот обрастёт функциями —
 * можно заменить на библиотеку TelegramBots, остальной код модуля это не затронет.
 */
@Component
class TelegramApi {

    private final RestClient http;

    TelegramApi(TelegramProperties props, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(40)); // больше, чем timeout long polling
        this.http = builder.requestFactory(factory)
                .baseUrl("https://api.telegram.org/bot" + props.token())
                .build();
    }

    JsonNode getUpdates(long offset) {
        return http.post().uri("/getUpdates")
                .body(Map.of("offset", offset, "timeout", 25, "allowed_updates", new String[]{"message"}))
                .retrieve().body(JsonNode.class);
    }

    void sendMessage(long chatId, String text) {
        http.post().uri("/sendMessage")
                .body(Map.of("chat_id", chatId, "text", text, "parse_mode", "HTML"))
                .retrieve().toBodilessEntity();
    }

    void sendTyping(long chatId) {
        http.post().uri("/sendChatAction")
                .body(Map.of("chat_id", chatId, "action", "typing"))
                .retrieve().toBodilessEntity();
    }

    /** Меню команд (кнопка «/»). scope — например, {"type":"default"} или {"type":"chat","chat_id":N}. */
    void setMyCommands(List<Map<String, String>> commands, Map<String, Object> scope) {
        http.post().uri("/setMyCommands")
                .body(Map.of("commands", commands, "scope", scope))
                .retrieve().toBodilessEntity();
    }
}
