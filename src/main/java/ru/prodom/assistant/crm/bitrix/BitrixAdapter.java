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
 *   <li>где лежит расшифровка звонка — зависит от ПО для звонков;</li>
 *   <li>как забирать сами сообщения открытых линий (imopenlines.session.history.get) — в активности только сводка.</li>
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
                                "DATE_CREATE")))
                .stream()
                .filter(d -> !d.path("CONTACT_ID").asText("").isEmpty())
                .peek(d -> dealContacts.put(d.path("ID").asText(), d.path("CONTACT_ID").asText()))
                .map(d -> new ImportedDeal(d.path("ID").asText(), d.path("CONTACT_ID").asText(),
                        d.path("ASSIGNED_BY_ID").asText(null), d.path("TITLE").asText(null),
                        stage(d.path("STAGE_ID").asText()),
                        // MOVED_TIME пуст, если сделку ни разу не двигали: тогда она на этапе с момента создания
                        instant(firstNonBlank(d.path("MOVED_TIME").asText(null), d.path("DATE_CREATE").asText(null)))))
                .toList();
    }

    @Override
    public List<ImportedInteraction> fetchInteractionsSince(Instant since) {
        return bitrix.list("crm.activity.list", Map.of(
                        "filter", Map.of(">LAST_UPDATED", iso(since)),
                        "select", List.of("ID", "OWNER_TYPE_ID", "OWNER_ID", "TYPE_ID", "PROVIDER_ID", "DIRECTION",
                                "START_TIME", "END_TIME", "SUBJECT", "DESCRIPTION", "RESPONSIBLE_ID")))
                .stream()
                .map(this::toInteraction)
                .filter(Objects::nonNull)
                .toList();
    }

    // ---------------------------------------------------------------------------------------------

    private ImportedInteraction toInteraction(JsonNode a) {
        int ownerType = a.path("OWNER_TYPE_ID").asInt();
        String ownerId = a.path("OWNER_ID").asText();
        String dealId = ownerType == OWNER_DEAL ? ownerId : null;
        String contactId = ownerType == OWNER_CONTACT ? ownerId : contactOfDeal(dealId);
        if (contactId == null) return null; // лиды и прочее пока не берём

        Channel channel = channel(a);
        Instant start = instant(a.path("START_TIME").asText(null));
        Integer duration = null;
        if (channel == Channel.CALL && a.hasNonNull("END_TIME")) {
            duration = (int) (instant(a.path("END_TIME").asText()).getEpochSecond() - start.getEpochSecond());
        }
        // TODO: для звонков подтягивать расшифровку из ПО для звонков; для чатов — сообщения сессии открытой линии.
        String content = firstNonBlank(a.path("DESCRIPTION").asText(null), a.path("SUBJECT").asText(null));

        return new ImportedInteraction("bx-activity-" + a.path("ID").asText(), contactId, dealId,
                a.path("RESPONSIBLE_ID").asText(null), channel,
                a.path("DIRECTION").asInt() == 1 ? Direction.INBOUND : Direction.OUTBOUND,
                start, content, duration);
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

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
