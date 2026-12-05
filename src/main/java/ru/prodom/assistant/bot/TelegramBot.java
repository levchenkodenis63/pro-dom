package ru.prodom.assistant.bot;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.ai.DailyDigest;
import ru.prodom.assistant.ai.DirectorAssistant;
import ru.prodom.assistant.bot.internal.BotRole;
import ru.prodom.assistant.bot.internal.TelegramUser;
import ru.prodom.assistant.bot.internal.TelegramUserRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Принимает вопросы руководителей и отвечает через {@link DirectorAssistant}; утром шлёт сводку. */
@Component
class TelegramBot {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final int TELEGRAM_LIMIT = 4000;

    private final TelegramProperties props;
    private final TelegramApi api;
    private final DirectorAssistant assistant;
    private final DailyDigest digest;
    private final TelegramUserRepository users;
    private long offset = 0;

    TelegramBot(TelegramProperties props, TelegramApi api, DirectorAssistant assistant, DailyDigest digest,
                TelegramUserRepository users) {
        this.props = props;
        this.api = api;
        this.assistant = assistant;
        this.digest = digest;
        this.users = users;
    }

    /** Задаёт меню команд (кнопка «/»): общее для всех + расширенное для админов. */
    @EventListener(ApplicationReadyEvent.class)
    void initCommands() {
        if (!props.enabled()) return;
        try {
            List<Map<String, String>> common = List.of(
                    Map.of("command", "start", "description", "Подсказка"),
                    Map.of("command", "digest", "description", "Сводка по отделу"));
            api.setMyCommands(common, Map.of("type", "default"));

            List<Map<String, String>> adminCommands = List.of(
                    Map.of("command", "start", "description", "Подсказка"),
                    Map.of("command", "digest", "description", "Сводка по отделу"),
                    Map.of("command", "add", "description", "Добавить пользователя"),
                    Map.of("command", "remove", "description", "Отключить пользователя"),
                    Map.of("command", "users", "description", "Список пользователей"));
            for (Long adminId : props.adminChatIds()) {
                api.setMyCommands(adminCommands, Map.of("type", "chat", "chat_id", adminId));
            }
        } catch (RuntimeException e) {
            log.warn("Не удалось задать меню команд: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 500)
    void poll() {
        if (!props.enabled()) return;
        try {
            for (JsonNode update : api.getUpdates(offset).path("result")) {
                offset = update.path("update_id").asLong() + 1;
                JsonNode msg = update.path("message");
                if (msg.hasNonNull("text")) {
                    long chatId = msg.path("chat").path("id").asLong();
                    String username = msg.path("from").path("username").asText(null);
                    handle(chatId, username, msg.path("text").asText());
                }
            }
        } catch (RuntimeException e) {
            log.warn("Ошибка опроса Telegram: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "${prodom.telegram.digest-cron:0 0 8 * * MON-FRI}", zone = "${prodom.timezone:Europe/Samara}")
    void morningDigest() {
        if (!props.enabled()) return;
        String text = toHtml(digest.build());
        recipients().forEach(chatId -> api.sendMessage(chatId, text));
    }

    private void handle(long chatId, String username, String text) {
        if (!allowed(chatId, username)) {
            log.info("Отказ в доступе: {} (chat {}): {}", nick(username), chatId, text);
            api.sendMessage(chatId, "Нет доступа. Ваш chat id: " + chatId + " — передайте его администратору.");
            return;
        }
        log.info("Сообщение от {} (chat {}): {}", nick(username), chatId, text);
        if (text.startsWith("/add ")) { addUser(chatId, text); return; }
        if (text.startsWith("/remove ")) { removeUser(chatId, text); return; }
        if (text.equals("/users")) { listUsers(chatId); return; }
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
            String answer = assistant.ask(chatId, text);
            log.info("Ответ {} (chat {}): {}", nick(username), chatId,
                    answer.length() > 200 ? answer.substring(0, 200) + "…" : answer);
            String limited = answer.length() > TELEGRAM_LIMIT ? answer.substring(0, TELEGRAM_LIMIT) + "…" : answer;
            api.sendMessage(chatId, toHtml(limited));
        } catch (RuntimeException e) {
            log.error("Ассистент не ответил", e);
            api.sendMessage(chatId, "Не получилось ответить, попробуйте ещё раз через минуту.");
        }
    }

    private static String nick(String username) {
        return username == null ? "без ника" : "@" + username;
    }

    private boolean admin(long chatId) {
        return props.adminChatIds().contains(chatId);
    }

    /** /add @username [менеджер] — добавить пользователя (по умолчанию директор); отключённого включает заново. */
    private void addUser(long chatId, String text) {
        if (!admin(chatId)) { api.sendMessage(chatId, "Только администратор может добавлять пользователей."); return; }
        String[] parts = text.trim().split("\\s+");
        String target = parts[1].replaceFirst("^@", "");
        BotRole role = parts.length > 2 && parts[2].equalsIgnoreCase("менеджер") ? BotRole.MANAGER : BotRole.DIRECTOR;
        Optional<TelegramUser> existing = users.findById(target);
        if (existing.isPresent()) {
            TelegramUser u = existing.get();
            if (u.isActive()) {
                api.sendMessage(chatId, "Пользователь @" + target + " уже добавлен.");
                return;
            }
            u.setActive(true);
            u.setRole(role);
            users.save(u);
            api.sendMessage(chatId, "Включил @" + target + " заново (" + role.title() + ").");
            log.info("Админ (chat {}) повторно включил {} ({})", chatId, target, role);
            return;
        }
        users.save(new TelegramUser(target, role));
        api.sendMessage(chatId, "Добавил @" + target + " (" + role.title() + "). Пусть напишет боту /start.");
        log.info("Админ (chat {}) добавил {} ({})", chatId, target, role);
    }

    /** /remove @username — отключить доступ (мягкое удаление). */
    private void removeUser(long chatId, String text) {
        if (!admin(chatId)) { api.sendMessage(chatId, "Только администратор может отключать пользователей."); return; }
        String target = text.substring("/remove ".length()).trim().replaceFirst("^@", "");
        Optional<TelegramUser> u = users.findById(target);
        if (u.isEmpty()) { api.sendMessage(chatId, "Пользователь @" + target + " не найден."); return; }
        TelegramUser user = u.get();
        user.setActive(false);
        users.save(user);
        api.sendMessage(chatId, "Отключил @" + target + ".");
        log.info("Админ (chat {}) отключил {}", chatId, target);
    }

    /** /users — список пользователей. */
    private void listUsers(long chatId) {
        if (!admin(chatId)) { api.sendMessage(chatId, "Только администратор может смотреть список пользователей."); return; }
        List<TelegramUser> all = users.findAll();
        if (all.isEmpty()) { api.sendMessage(chatId, "Пользователей пока нет."); return; }
        String text = all.stream()
                .map(u -> "• @" + u.getUsername() + " — " + u.getRole().title()
                        + (u.isActive() ? "" : " ❌ отключён")
                        + (u.getChatId() == null ? " (ещё не входил)" : ""))
                .collect(Collectors.joining("\n"));
        api.sendMessage(chatId, text);
    }

    /** Доступ: админ по chat id ИЛИ активный пользователь (по chat id либо по username — дописываем id при первом входе). */
    private boolean allowed(long chatId, String username) {
        if (admin(chatId)) return true;
        Optional<TelegramUser> byChat = users.findByChatId(chatId);
        if (byChat.isPresent()) return byChat.get().isActive();
        if (username != null) {
            Optional<TelegramUser> u = users.findById(username);
            if (u.isPresent()) {
                TelegramUser user = u.get();
                if (!user.isActive()) return false;
                if (user.getChatId() == null) { user.setChatId(chatId); users.save(user); }
                return true;
            }
        }
        return false;
    }

    /** Все получатели (админы + активные пользователи с известным chat id) — для сводки и алертов. */
    private Set<Long> recipients() {
        Set<Long> ids = new HashSet<>(props.adminChatIds());
        users.findAll().forEach(u -> { if (u.isActive() && u.getChatId() != null) ids.add(u.getChatId()); });
        return ids;
    }

    /** Преобразует **жирный** в <b>жирный</b> для HTML-разметки Telegram; остальное экранирует. */
    static String toHtml(String text) {
        if (text == null) return null;
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return escaped.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>");
    }
}
