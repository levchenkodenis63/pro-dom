package ru.prodom.assistant.core;

/** Этапы сделки и норма (в днях), сколько сделка может стоять на этапе. Уточняется на этапе 1. */
public enum DealStage {
    REQUEST("Заявка", 1),
    INFO_GATHERING("Сбор информации", 5),
    ESTIMATE("Расчёт сметы", 5),
    PROPOSAL_SENT("КП отправлено", 7),
    CONTRACT("Договор", 7),
    WON("Сделка успешна", 0),
    LOST("Сделка проиграна", 0);

    private final String title;
    private final int normDays;

    DealStage(String title, int normDays) {
        this.title = title;
        this.normDays = normDays;
    }

    public String title() { return title; }
    public int normDays() { return normDays; }
    public boolean isOpen() { return this != WON && this != LOST; }
}
