package ru.prodom.assistant.crm;

import ru.prodom.assistant.core.ImportCommands.*;

import java.time.Instant;
import java.util.List;

/**
 * Порт CRM: что система умеет получать из любой CRM.
 * Адаптер сам переводит данные CRM в модель ядра ({@link ru.prodom.assistant.core.ImportCommands}).
 */
public interface CrmPort {

    /** Название источника для логов и настроек. */
    String name();

    List<ImportedEmployee> fetchEmployees();

    List<ImportedClient> fetchClientsChangedSince(Instant since);

    List<ImportedDeal> fetchDealsChangedSince(Instant since);

    /** Звонки (с расшифровками), сообщения из открытых линий, встречи, комментарии. */
    List<ImportedInteraction> fetchInteractionsSince(Instant since);
}
