package ru.prodom.assistant.ai;

/** Статус клиента по оценке ИИ. */
public enum ClientStatus {
    OK("В работе"),
    ATTENTION("Нужен контроль"),
    AT_RISK("Риск потери");

    private final String title;

    ClientStatus(String title) { this.title = title; }

    public String title() { return title; }
}
