package ru.prodom.assistant.bot;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Set;

/**
 * @param token        токен бота от @BotFather
 * @param adminChatIds администраторы бота (chat id) — могут добавлять пользователей через /add
 */
@ConfigurationProperties("prodom.telegram")
public record TelegramProperties(String token, Set<Long> adminChatIds) {

    public TelegramProperties {
        adminChatIds = adminChatIds == null ? Set.of() : Set.copyOf(adminChatIds);
    }

    public boolean enabled() {
        return token != null && !token.isBlank();
    }
}
