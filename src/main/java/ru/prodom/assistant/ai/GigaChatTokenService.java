package ru.prodom.assistant.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Получает и кэширует access token GigaChat (OAuth2).
 * Токен короткоживущий (~30 минут), поэтому обновляем за 5 минут до истечения.
 */
@Component
public class GigaChatTokenService {

    private static final Logger log = LoggerFactory.getLogger(GigaChatTokenService.class);
    private static final Duration REFRESH_AHEAD = Duration.ofMinutes(5);

    private final String tokenUrl;
    private final RestClient http;
    private volatile String token;
    private volatile Instant expiresAt = Instant.EPOCH;

    public GigaChatTokenService(AiProperties props, RestClient.Builder builder) {
        this.tokenUrl = props.gigachatTokenUrl();
        this.http = GigaChatHttp.builder(props.trustAllSsl()).build();
    }

    /** Вернуть валидный access token для переданного Authorization key. */
    public synchronized String token(String authorizationKey) {
        if (Instant.now().isAfter(expiresAt.minus(REFRESH_AHEAD))) {
            refresh(authorizationKey);
        }
        return token;
    }

    private void refresh(String authorizationKey) {
        String auth = authorizationKey.startsWith("Basic ") ? authorizationKey : "Basic " + authorizationKey;
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("scope", "GIGACHAT_API_PERS");
        JsonNode resp = http.post()
                .uri(tokenUrl)
                .header("Authorization", auth)
                .header("RqUID", UUID.randomUUID().toString())
                .header("Accept", "application/json")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        this.token = resp.path("access_token").asText();
        long expiresMs = resp.path("expires_at").asLong();
        this.expiresAt = expiresMs > 0 ? Instant.ofEpochMilli(expiresMs) : Instant.now().plus(Duration.ofMinutes(29));
        log.info("GigaChat access token обновлён, действует до {}", expiresAt);
    }
}
