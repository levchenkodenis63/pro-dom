package ru.prodom.assistant.crm.bitrix;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Тонкий клиент REST API Битрикс24 через входящий вебхук.
 * Документация методов: https://apidocs.bitrix24.ru/
 */
@Component
class BitrixClient {

    private final RestClient http;

    BitrixClient(BitrixProperties props, RestClient.Builder builder) {
        String baseUrl = props.webhookUrl();
        // Пустой вебхук (не настроен) тоже считается отсутствием: иначе RestClient падает с "URI with undefined scheme".
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "http://localhost";
        this.http = builder.baseUrl(baseUrl).build();
    }

    JsonNode call(String method, Map<String, Object> params) {
        return http.post()
                .uri("/{method}.json", method)
                .body(params)
                .retrieve()
                .body(JsonNode.class);
    }

    /** Списочные методы Битрикса отдают по 50 записей; листаем через параметр start. */
    List<JsonNode> list(String method, Map<String, Object> params) {
        List<JsonNode> all = new ArrayList<>();
        Integer start = 0;
        while (start != null) {
            Map<String, Object> page = new java.util.HashMap<>(params);
            page.put("start", start);
            JsonNode resp = call(method, page);
            JsonNode result = resp.path("result");
            // crm.item.list и некоторые другие методы кладут список глубже — разбирать в адаптере
            (result.isArray() ? result : result.path("items")).forEach(all::add);
            start = resp.has("next") ? resp.get("next").asInt() : null;
        }
        return all;
    }
}
