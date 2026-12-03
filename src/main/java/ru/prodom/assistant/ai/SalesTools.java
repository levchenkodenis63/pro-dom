package ru.prodom.assistant.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.SalesQueries;

import java.util.UUID;

/**
 * Инструменты, через которые модель сама достаёт факты из ядра.
 * Каждый результат обезличивается тем же словарём, что и вопрос.
 */
@Component
class SalesTools {

    private final SalesQueries queries;
    private final Anonymizer anonymizer;
    private final ObjectMapper json;

    SalesTools(SalesQueries queries, Anonymizer anonymizer, ObjectMapper json) {
        this.queries = queries;
        this.anonymizer = anonymizer;
        this.json = json;
    }

    @Tool(description = "Найти клиентов по имени или метке (например, Клиент_1). Возвращает id, этап сделки, менеджера, дни без движения.")
    String findClients(@ToolParam(description = "Имя, фамилия или метка клиента") String name) {
        return out(queries.findClients(anonymizer.resolve(name)));
    }

    @Tool(description = "Полная хронология клиента: звонки, сообщения, встречи по датам. Нужен id из findClients.")
    String clientTimeline(@ToolParam(description = "id клиента") String clientId) {
        return out(queries.clientCard(UUID.fromString(clientId)).orElse(null));
    }

    @Tool(description = "Сделки, которые стоят без движения дольше нормы своего этапа, от самых долгих.")
    String stalledDeals() {
        return out(queries.stalledDeals(0));
    }

    @Tool(description = "Показатели менеджеров: сделки в работе, зависшие, доля дошедших до договора. Пустое имя — все менеджеры.")
    String managerStats(@ToolParam(description = "Имя или метка менеджера, можно пусто", required = false) String name) {
        return out(queries.managers(anonymizer.resolve(name)));
    }

    @Tool(description = "Сводка по отделу продаж: открытые сделки по этапам, зависшие, менеджеры.")
    String salesSummary() {
        return out(queries.summary());
    }

    private String out(Object value) {
        try {
            return anonymizer.hide(json.writeValueAsString(value));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
