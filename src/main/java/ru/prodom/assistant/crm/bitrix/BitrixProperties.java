package ru.prodom.assistant.crm.bitrix;

import org.springframework.boot.context.properties.ConfigurationProperties;
import ru.prodom.assistant.core.DealStage;

import java.util.Map;

/**
 * @param webhookUrl       входящий вебхук Битрикс24, например {@code https://prodom.bitrix24.ru/rest/1/xxxxxxxx/}
 * @param applicationToken токен исходящего вебхука — им Битрикс подписывает события, которые шлёт нам
 * @param stageMapping     соответствие STAGE_ID сделки в Битриксе этапам ядра (заполняется на этапе 1)
 */
@ConfigurationProperties("prodom.bitrix")
public record BitrixProperties(String webhookUrl, String applicationToken, Map<String, DealStage> stageMapping) {

    public BitrixProperties {
        stageMapping = stageMapping == null ? Map.of() : Map.copyOf(stageMapping);
    }
}
