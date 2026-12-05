package ru.prodom.assistant.bot.internal;

/** Роль пользователя Telegram-бота. */
public enum BotRole {

    DIRECTOR("директор"),
    MANAGER("менеджер");

    private final String title;

    BotRole(String title) { this.title = title; }

    public String title() { return title; }
}
