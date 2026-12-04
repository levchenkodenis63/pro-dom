package ru.prodom.assistant.bot;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.ai.VerdictEvents;

/** Отправляет руководителю в Telegram мгновенное уведомление о появлении риска потери. */
@Component
class RiskNotifier {

    private final TelegramProperties props;
    private final TelegramApi api;

    RiskNotifier(TelegramProperties props, TelegramApi api) {
        this.props = props;
        this.api = api;
    }

    @ApplicationModuleListener
    void on(VerdictEvents.RiskDetected event) {
        if (!props.enabled()) return;
        String verdict = event.verdict() == null ? "" : event.verdict();
        String recommendation = event.recommendation() == null ? "" : event.recommendation();
        String text = "🔴 Риск потери: **" + event.clientName() + "**\n\n"
                + verdict + "\n\n📌 " + recommendation;
        String html = TelegramBot.toHtml(text);
        props.allowedChatIds().forEach(chatId -> api.sendMessage(chatId, html));
    }
}
