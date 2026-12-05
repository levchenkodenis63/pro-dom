package ru.prodom.assistant.bot.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Пользователь Telegram-бота. username — ключ (приглашение); chat_id заполняется при первом входе. */
@Entity
@Table(name = "telegram_user")
public class TelegramUser {

    @Id
    private String username;

    @Column(name = "chat_id", unique = true)
    private Long chatId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BotRole role;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TelegramUser() { }

    public TelegramUser(String username, BotRole role) {
        this.username = username;
        this.role = role;
        this.createdAt = Instant.now();
    }

    public String getUsername() { return username; }
    public Long getChatId() { return chatId; }
    public BotRole getRole() { return role; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }

    public void setChatId(Long chatId) { this.chatId = chatId; }
    public void setActive(boolean active) { this.active = active; }
    public void setRole(BotRole role) { this.role = role; }
}
