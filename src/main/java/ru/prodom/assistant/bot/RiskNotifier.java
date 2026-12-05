package ru.prodom.assistant.bot;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.prodom.assistant.ai.VerdictEvents;
import ru.prodom.assistant.bot.internal.TelegramUserRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Отправляет руководителю в Telegram мгновенное уведомление о появлении риска потери. */
@Component
class RiskNotifier {

    private static final Duration DEDUP_WINDOW = Duration.ofMinutes(10);
    private static final Logger log = LoggerFactory.getLogger(RiskNotifier.class);

    private final TelegramProperties props;
    private final TelegramApi api;
    private final TelegramUserRepository users;
    /** clientId → когда последний раз уведомляли: защита от спама при параллельном пересчёте вердикта. */
    private final Map<UUID, Instant> lastNotified = new ConcurrentHashMap<>();

    RiskNotifier(TelegramProperties props, TelegramApi api, TelegramUserRepository users) {
        this.props = props;
        this.api = api;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(VerdictEvents.RiskDetected event) {
        if (!props.enabled()) return;
        Instant now = Instant.now();
        Instant last = lastNotified.get(event.clientId());
        if (last != null && last.isAfter(now.minus(DEDUP_WINDOW))) {
            log.info("Пропускаю повторное уведомление о риске: {}", event.clientName());
            return; // недавно уже уведомляли по этому клиенту — не спамим
        }
        lastNotified.put(event.clientId(), now);
        log.info("Уведомление о риске: {}", event.clientName());

        String verdict = event.verdict() == null ? "" : event.verdict();
        String recommendation = event.recommendation() == null ? "" : event.recommendation();
        String text = "🔴 Риск потери: **" + event.clientName() + "**\n\n"
                + verdict + "\n\n📌 " + recommendation;
        String html = TelegramBot.toHtml(text);
        recipients().forEach(chatId -> api.sendMessage(chatId, html));
    }

    private Set<Long> recipients() {
        Set<Long> ids = new HashSet<>(props.adminChatIds());
        users.findAll().forEach(u -> { if (u.isActive() && u.getChatId() != null) ids.add(u.getChatId()); });
        return ids;
    }
}
