package ru.prodom.assistant.bot;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Set;

/**
 * @param token          токен бота от @BotFather
 * @param allowedChatIds кому бот отвечает (директора, главный менеджер); остальным — отказ
 */
@ConfigurationProperties("prodom.telegram")
public record TelegramProperties(String token, Set<Long> allowedChatIds) {

    public TelegramProperties {
        allowedChatIds = allowedChatIds == null ? Set.of() : Set.copyOf(allowedChatIds);
    }

    public boolean enabled() {
        return token != null && !token.isBlank();
    }
}
