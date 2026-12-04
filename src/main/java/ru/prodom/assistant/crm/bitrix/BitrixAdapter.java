package ru.prodom.assistant.crm.bitrix;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.Channel;
import ru.prodom.assistant.core.DealStage;
import ru.prodom.assistant.core.Direction;
import ru.prodom.assistant.core.ImportCommands.*;
import ru.prodom.assistant.crm.CrmPort;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Реализация {@link CrmPort} для Битрикс24.
 *
 * <p>Что ещё уточнить на этапе 1 (помечено TODO):
 * <ul>
 *   <li>соответствие этапов сделки ({@code prodom.bitrix.stage-mapping});</li>
 *   <li>где лежит расшифровка звонка — зависит от ПО для звонков.</li>
 * </ul>
 */
@Component
class BitrixAdapter implements CrmPort {

    private static final int OWNER_DEAL = 2;
    private static final int OWNER_CONTACT = 3;
    private static final int TYPE_CALL = 2;
    private static final String PROVIDER_OPEN_LINE = "IMOPENLINES_SESSION";

    private final BitrixClient bitrix;
    private final BitrixProperties props;
    /** dealId → contactId, чтобы привязывать взаимодействия сделки к клиенту. */
    private final Map<String, String> dealContacts = new ConcurrentHashMap<>();

    BitrixAdapter(BitrixClient bitrix, BitrixProperties props) {
        this.bitrix = bitrix;
        this.props = props;
    }

    @Override
    public String name() {
        return "Битрикс24";
    }

    @Override
    public List<ImportedEmployee> fetchEmployees() {
        return bitrix.list("user.get", Map.of("FILTER", Map.of("USER_TYPE", "employee"))).stream()
                .map(u -> new ImportedEmployee(u.path("ID").asText(),
                        (u.path("NAME").asText("") + " " + u.path("LAST_NAME").asText("")).trim(),
                        u.path("ACTIVE").asBoolean(true)))
                .toList();
    }

    @Override
    public List<ImportedClient> fetchClientsChangedSince(Instant since) {
        return bitrix.list("crm.contact.list", Map.of(
                        "filter", Map.of(">DATE_MODIFY", iso(since)),
                        "select", List.of("ID", "NAME", "LAST_NAME", "PHONE", "ASSIGNED_BY_ID", "COMMENTS")))
                .stream()
                .map(c -> new ImportedClient(c.path("ID").asText(),
                        (c.path("NAME").asText("") + " " + c.path("LAST_NAME").asText("")).trim(),
                        c.path("PHONE").path(0).path("VALUE").asText(null),
                        c.path("COMMENTS").asText(null), // TODO: краткое описание запроса — отдельное поле сделки?
                        c.path("ASSIGNED_BY_ID").asText(null)))
                .toList();
    }

    @Override
    public List<ImportedDeal> fetchDealsChangedSince(Instant since) {
        return bitrix.list("crm.deal.list", Map.of(
                        "filter", Map.of(">DATE_MODIFY", iso(since)),
                        "select", List.of("ID", "TITLE", "CONTACT_ID", "ASSIGNED_BY_ID", "STAGE_ID", "MOVED_TIME",
                                "DATE_CREATE", "OPPORTUNITY", "CURRENCY_ID", "BEGINDATE", "CLOSEDATE",
                                "SOURCE_ID", "SOURCE_DESCRIPTION", "COMMENTS", "LAST_ACTIVITY_TIME")))
                .stream()
                .filter(d -> !d.path("CONTACT_ID").asText("").isEmpty())
                .peek(d -> dealContacts.put(d.path("ID").asText(), d.path("CONTACT_ID").asText()))
                .map(d -> new ImportedDeal(d.path("ID").asText(), d.path("CONTACT_ID").asText(),
                        d.path("ASSIGNED_BY_ID").asText(null), d.path("TITLE").asText(null),
                        stage(d.path("STAGE_ID").asText()),
                        // MOVED_TIME пуст, если сделку ни разу не двигали: тогда она на этапе с момента создания
                        instant(firstNonBlank(d.path("MOVED_TIME").asText(null), d.path("DATE_CREATE").asText(null))),
                        doubleOrNull(d.path("OPPORTUNITY")), d.path("CURRENCY_ID").asText(null),
                        instantOrNull(d.path("BEGINDATE").asText(null)), instantOrNull(d.path("CLOSEDATE").asText(null)),
                        d.path("SOURCE_ID").asText(null), d.path("SOURCE_DESCRIPTION").asText(null),
                        d.path("COMMENTS").asText(null), instantOrNull(d.path("LAST_ACTIVITY_TIME").asText(null))))
                .toList();
    }

    @Override
    public List<ImportedInteraction> fetchInteractionsSince(Instant since) {
        List<JsonNode> activities = bitrix.list("crm.activity.list", Map.of(
                "filter", Map.of(">LAST_UPDATED", iso(since)),
                "select", List.of("ID", "OWNER_TYPE_ID", "OWNER_ID", "TYPE_ID", "PROVIDER_ID", "DIRECTION",
                        "START_TIME", "END_TIME", "SUBJECT", "DESCRIPTION", "RESPONSIBLE_ID")));
        List<ImportedInteraction> out = new ArrayList<>();
        for (JsonNode a : activities) {
            if (PROVIDER_OPEN_LINE.equals(a.path("PROVIDER_ID").asText())) {
                // Открытая линия: вместо сводной активности раскладываем реальные сообщения диалога.
                out.addAll(openLineInteractions(a));
            } else {
                ImportedInteraction i = toInteraction(a);
                if (i != null) out.add(i);
            }
        }
        // Заметки/комментарии менеджера на сделке — тоже часть хронологии клиента.
        out.addAll(fetchComments(since));
        return out;
    }

    // ---------------------------------------------------------------------------------------------

    private ImportedInteraction toInteraction(JsonNode a) {
        int ownerType = a.path("OWNER_TYPE_ID").asInt();
        String ownerId = a.path("OWNER_ID").asText();
        String dealId = ownerType == OWNER_DEAL ? ownerId : null;
        String contactId = ownerType == OWNER_CONTACT ? ownerId : contactOfDeal(dealId);
        if (contactId == null) return null; // лиды и прочее пока не берём

        Instant start = instant(a.path("START_TIME").asText(null));
        // Плановые задачи/дела с датой в будущем — не свершившиеся события, в историю не попадают.
        if (start.isAfter(Instant.now())) return null;
        Channel channel = channel(a);
        Integer duration = null;
        if (channel == Channel.CALL && a.hasNonNull("END_TIME")) {
            duration = (int) (instant(a.path("END_TIME").asText()).getEpochSecond() - start.getEpochSecond());
        }
        // TODO: для звонков подтягивать расшифровку из ПО для звонков.
        String content = firstNonBlank(a.path("DESCRIPTION").asText(null), a.path("SUBJECT").asText(null));

        return new ImportedInteraction("bx-activity-" + a.path("ID").asText(), contactId, dealId,
                a.path("RESPONSIBLE_ID").asText(null), channel,
                a.path("DIRECTION").asInt() == 1 ? Direction.INBOUND : Direction.OUTBOUND,
                start, content, duration);
    }

    /** Сообщения диалога открытой линии как отдельные взаимодействия (вместо сводной активности). */
    private List<ImportedInteraction> openLineInteractions(JsonNode activity) {
        int ownerType = activity.path("OWNER_TYPE_ID").asInt();
        String ownerId = activity.path("OWNER_ID").asText();
        String dealExternalId = ownerType == OWNER_DEAL ? ownerId : null;
        String contactExternalId = ownerType == OWNER_CONTACT ? ownerId : contactOfDeal(dealExternalId);
        if (contactExternalId == null) return List.of();

        String crmType = ownerType == OWNER_DEAL ? "deal" : "contact";
        String chatId = openLineChatId(crmType, ownerId);
        if (chatId == null) return List.of();

        return openLineMessages(chatId, contactExternalId, dealExternalId);
    }

    /** CHAT_ID диалога открытой линии, привязанного к объекту CRM. */
    private String openLineChatId(String crmType, String ownerId) {
        JsonNode resp = bitrix.call("imopenlines.crm.chat.get", Map.of(
                "CRM_ENTITY_TYPE", crmType, "CRM_ENTITY", Integer.valueOf(ownerId), "ACTIVE_ONLY", "N"));
        JsonNode result = resp.path("result");
        if (!result.isArray() || result.isEmpty()) return null;
        return result.get(0).path("CHAT_ID").asText(null);
    }

    /** Все реальные сообщения чата (системные отбрасываем), с постраничной дозагрузкой. */
    private List<ImportedInteraction> openLineMessages(String chatId, String contactExternalId, String dealExternalId) {
        List<ImportedInteraction> out = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        params.put("CHAT_ID", Integer.valueOf(chatId));
        params.put("LIMIT", 200);
        for (int guard = 0; guard < 20; guard++) {
            JsonNode resp = bitrix.call("imopenlines.session.history.get", params);
            JsonNode result = resp.path("result");
            JsonNode users = result.path("users");
            Iterator<Map.Entry<String, JsonNode>> it = result.path("message").fields();
            while (it.hasNext()) {
                ImportedInteraction i = toMessage(it.next().getValue(), users, contactExternalId, dealExternalId);
                if (i != null) out.add(i);
            }
            if (!result.path("hasNextPage").asBoolean(false)) break;
            params.put("LAST_ID", result.path("nextId").asInt());
            params.put("LAST_DATE", result.path("nextDate").asInt());
        }
        return out;
    }

    /** Одно сообщение диалога → взаимодействие. Системные (senderid=0) пропускаем. */
    private ImportedInteraction toMessage(JsonNode msg, JsonNode users, String contactExternalId, String dealExternalId) {
        String senderId = msg.path("senderid").asText();
        if ("0".equals(senderId)) return null;
        JsonNode sender = users.path(senderId);
        boolean client = sender.path("connector").asBoolean(false);

        Instant occurredAt = instant(msg.path("date").asText(null));
        if (occurredAt.isAfter(Instant.now())) return null;
        String content = stripBbCode(msg.path("text").asText(""));
        if (content == null || content.isBlank()) return null;

        return new ImportedInteraction("imol-msg-" + msg.path("id").asText(), contactExternalId, dealExternalId,
                client ? null : senderId, Channel.TELEGRAM,
                client ? Direction.INBOUND : Direction.OUTBOUND,
                occurredAt, content, null);
    }

    /** Убирает BBCode-разметку ([b], [URL=...], [USER=...]) из текста сообщения. */
    private static String stripBbCode(String text) {
        return text == null ? null : text.replaceAll("\\[[^]]*]", "").trim();
    }

    /** Комментарии в ленте сделок (заметки менеджера на сделке). */
    private List<ImportedInteraction> fetchComments(Instant since) {
        List<ImportedInteraction> out = new ArrayList<>();
        // crm.timeline.comment.list не умеет фильтровать по дате, поэтому идём по каждой сделке и фильтруем сами.
        // TODO: при росте числа сделок — брать только сделки с недавней активностью, чтобы не дёргать каждую.
        List<JsonNode> deals = bitrix.list("crm.deal.list", Map.of("select", List.of("ID", "CONTACT_ID")));
        for (JsonNode d : deals) {
            String dealId = d.path("ID").asText();
            String contactId = d.path("CONTACT_ID").asText("");
            if (contactId.isEmpty()) continue;
            Map<String, Object> filter = new HashMap<>();
            filter.put("ENTITY_ID", Integer.valueOf(dealId));
            filter.put("ENTITY_TYPE", "deal");
            Map<String, Object> params = new HashMap<>();
            params.put("filter", filter);
            params.put("select", List.of("ID", "CREATED", "COMMENT", "AUTHOR_ID"));
            for (JsonNode c : bitrix.list("crm.timeline.comment.list", params)) {
                ImportedInteraction i = toComment(c, dealId, contactId, since);
                if (i != null) out.add(i);
            }
        }
        return out;
    }

    private ImportedInteraction toComment(JsonNode c, String dealExternalId, String contactExternalId, Instant since) {
        Instant created = instant(c.path("CREATED").asText(null));
        if (!created.isAfter(since) || created.isAfter(Instant.now())) return null;
        String comment = stripBbCode(c.path("COMMENT").asText(null));
        if (comment == null || comment.isBlank()) return null;
        return new ImportedInteraction("bx-comment-" + c.path("ID").asText(), contactExternalId, dealExternalId,
                c.path("AUTHOR_ID").asText(null), Channel.NOTE, Direction.OUTBOUND, created, comment, null);
    }

    private Channel channel(JsonNode a) {
        if (a.path("TYPE_ID").asInt() == TYPE_CALL) return Channel.CALL;
        if (PROVIDER_OPEN_LINE.equals(a.path("PROVIDER_ID").asText())) {
            // TODO: различать Telegram и Max по коннектору открытой линии (зависит от выбранного коннектора).
            return Channel.TELEGRAM;
        }
        return Channel.NOTE;
    }

    private String contactOfDeal(String dealId) {
        if (dealId == null) return null;
        return dealContacts.computeIfAbsent(dealId, id -> {
            JsonNode deal = bitrix.call("crm.deal.get", Map.of("id", id)).path("result");
            String contact = deal.path("CONTACT_ID").asText("");
            return contact.isEmpty() ? null : contact;
        });
    }

    private DealStage stage(String bitrixStageId) {
        DealStage mapped = props.stageMapping().get(bitrixStageId);
        if (mapped != null) return mapped;
        if (bitrixStageId.endsWith("WON")) return DealStage.WON;
        if (bitrixStageId.endsWith("LOSE")) return DealStage.LOST;
        return DealStage.REQUEST;
    }

    private static String iso(Instant i) {
        return i.atOffset(ZoneOffset.UTC).toString();
    }

    private static Instant instant(String bitrixDate) {
        return bitrixDate == null || bitrixDate.isBlank() ? Instant.now() : OffsetDateTime.parse(bitrixDate).toInstant();
    }

    /** Как {@link #instant(String)}, но пустая дата даёт {@code null}, а не «сейчас» (для опциональных дат сделки). */
    private static Instant instantOrNull(String bitrixDate) {
        return bitrixDate == null || bitrixDate.isBlank() ? null : OffsetDateTime.parse(bitrixDate).toInstant();
    }

    /** Сумма сделки: Битрикс отдаёт её строкой, парсим в double; null при отсутствии/нечисловом значении. */
    private static Double doubleOrNull(JsonNode node) {
        String s = node == null ? null : node.asText(null);
        if (s == null || s.isBlank()) return null;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
