package ru.prodom.assistant.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.Channel;
import ru.prodom.assistant.core.Direction;
import ru.prodom.assistant.core.SalesQueries;
import ru.prodom.assistant.core.SalesViews.ClientSummary;
import ru.prodom.assistant.core.SalesViews.DealView;
import ru.prodom.assistant.core.SalesViews.PersonKind;
import ru.prodom.assistant.core.SalesViews.PersonName;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Инструменты, через которые модель сама достаёт факты из ядра.
 * Каждый результат обезличивается тем же словарём, что и вопрос.
 */
@Component
class SalesTools {

    private final SalesQueries queries;
    private final VerdictQueries verdicts;
    private final Anonymizer anonymizer;
    private final ObjectMapper json;
    private final ZoneId zone;

    SalesTools(SalesQueries queries, VerdictQueries verdicts, Anonymizer anonymizer, ObjectMapper json,
               @Value("${prodom.timezone:Europe/Samara}") String timezone) {
        this.queries = queries;
        this.verdicts = verdicts;
        this.anonymizer = anonymizer;
        this.json = json;
        this.zone = ZoneId.of(timezone);
    }

    @Tool(description = "Найти клиентов по имени/фамилии или метке. Может вернуть нескольких однофамильцев — покажи всех и уточни, о ком речь. Возвращает id, имя, телефон, этап сделки, менеджера, дни без движения.")
    String findClients(@ToolParam(description = "Имя, фамилия или метка клиента") String name) {
        return out(queries.findClients(anonymizer.resolve(name)));
    }

    /** Хронология с временем в часовом поясе руководителя (Самара, UTC+4), а не в UTC. */
    record TimelineView(String at, Channel channel, Direction direction, String employeeName,
                        String content, Integer durationSec) { }

    record ClientTimelineView(ClientSummary client, String phone, DealView deal, List<TimelineView> timeline) { }

    @Tool(description = "Полная хронология клиента: звонки, сообщения, встречи по датам. Нужен id из findClients.")
    String clientTimeline(@ToolParam(description = "id клиента") String clientId) {
        var card = queries.clientCard(UUID.fromString(clientId)).orElse(null);
        if (card == null) return out(null);
        DateTimeFormatter ts = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        List<TimelineView> timeline = card.timeline().stream()
                .map(t -> new TimelineView(ts.format(t.at().atZone(zone)), t.channel(), t.direction(),
                        t.employeeName(), t.content(), t.durationSec()))
                .toList();
        return out(new ClientTimelineView(card.client(), card.phone(), card.deal(), timeline));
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

    /** Клиент + его вердикт ИИ (для списков «кто под риском», «кто требует внимания»). */
    record StatusClient(String name, String status, String verdict, String recommendation) { }

    @Tool(description = "Клиенты по статусу вердикта ИИ: AT_RISK (риск потери), ATTENTION (нужен контроль) или OK (в работе). Возвращает имя, вердикт и рекомендацию.")
    String clientsByStatus(@ToolParam(description = "Статус вердикта: AT_RISK, ATTENTION или OK") String status) {
        ClientStatus cs;
        try {
            cs = ClientStatus.valueOf(status);
        } catch (IllegalArgumentException e) {
            return out("Неизвестный статус: " + status + " (допустимо AT_RISK, ATTENTION, OK)");
        }
        Map<UUID, String> names = queries.knownPeople().stream()
                .filter(p -> p.kind() == PersonKind.CLIENT)
                .collect(Collectors.toMap(PersonName::id, PersonName::name));
        List<StatusClient> result = verdicts.withStatus(cs).stream()
                .map(v -> new StatusClient(names.getOrDefault(v.clientId(), v.clientId().toString()),
                        v.statusTitle(), v.verdict(), v.recommendation()))
                .toList();
        return out(result);
    }

    private String out(Object value) {
        try {
            return anonymizer.hide(json.writeValueAsString(value));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
