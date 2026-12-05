package ru.prodom.assistant.bot;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.ai.VerdictEvents;
import ru.prodom.assistant.bot.internal.TelegramUserRepository;

import java.util.HashSet;
import java.util.Set;

/** Отправляет руководителю в Telegram мгновенное уведомление о появлении риска потери. */
@Component
class RiskNotifier {

    private final TelegramProperties props;
    private final TelegramApi api;
    private final TelegramUserRepository users;

    RiskNotifier(TelegramProperties props, TelegramApi api, TelegramUserRepository users) {
        this.props = props;
        this.api = api;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(VerdictEvents.RiskDetected event) {
        if (!props.enabled()) return;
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
