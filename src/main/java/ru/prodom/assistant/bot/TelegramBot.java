package ru.prodom.assistant.bot;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.ai.DailyDigest;
import ru.prodom.assistant.ai.DirectorAssistant;

/** Принимает вопросы руководителей и отвечает через {@link DirectorAssistant}; утром шлёт сводку. */
@Component
class TelegramBot {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final int TELEGRAM_LIMIT = 4000;

    private final TelegramProperties props;
    private final TelegramApi api;
    private final DirectorAssistant assistant;
    private final DailyDigest digest;
    private long offset = 0;

    TelegramBot(TelegramProperties props, TelegramApi api, DirectorAssistant assistant, DailyDigest digest) {
        this.props = props;
        this.api = api;
        this.assistant = assistant;
        this.digest = digest;
    }

    @Scheduled(fixedDelay = 500)
    void poll() {
        if (!props.enabled()) return;
        try {
            for (JsonNode update : api.getUpdates(offset).path("result")) {
                offset = update.path("update_id").asLong() + 1;
                JsonNode msg = update.path("message");
                if (msg.hasNonNull("text")) handle(msg.path("chat").path("id").asLong(), msg.path("text").asText());
            }
        } catch (RuntimeException e) {
            log.warn("Ошибка опроса Telegram: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "${prodom.telegram.digest-cron:0 0 8 * * MON-FRI}", zone = "${prodom.timezone:Europe/Samara}")
    void morningDigest() {
        if (!props.enabled()) return;
        String text = toHtml(digest.build());
        props.allowedChatIds().forEach(chatId -> api.sendMessage(chatId, text));
    }

    private void handle(long chatId, String text) {
        if (!props.allowedChatIds().contains(chatId)) {
            api.sendMessage(chatId, "Нет доступа. Ваш chat id: " + chatId + " — передайте его администратору.");
            return;
        }
        if (text.equals("/start")) {
            api.sendMessage(chatId, "Спросите про любого клиента, менеджера или зависшие сделки. /digest — сводка.");
            return;
        }
        if (text.equals("/digest")) {
            api.sendMessage(chatId, toHtml(digest.build()));
            return;
        }
        api.sendTyping(chatId);
        try {
            String answer = assistant.ask(text);
            String limited = answer.length() > TELEGRAM_LIMIT ? answer.substring(0, TELEGRAM_LIMIT) + "…" : answer;
            api.sendMessage(chatId, toHtml(limited));
        } catch (RuntimeException e) {
            log.error("Ассистент не ответил", e);
            api.sendMessage(chatId, "Не получилось ответить, попробуйте ещё раз через минуту.");
        }
    }

    /** Преобразует **жирный** в <b>жирный</b> для HTML-разметки Telegram; остальное экранирует. */
    static String toHtml(String text) {
        if (text == null) return null;
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return escaped.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>");
    }
}
