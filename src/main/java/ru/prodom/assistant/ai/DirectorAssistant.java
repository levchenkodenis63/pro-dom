package ru.prodom.assistant.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Помощник руководителя: отвечает на вопросы о клиентах, сделках и менеджерах.
 * Образец для следующих ассистентов: свой системный промпт + набор инструментов + общий ModelRouter и Anonymizer.
 */
@Service
public class DirectorAssistant {

    private final ModelRouter models;
    private final Anonymizer anonymizer;
    private final SalesTools tools;
    private final String systemPrompt;
    private final ZoneId zone;
    /** ключ беседы (chatId бота или session веб-чата) → последний обмен в реальных именах; подставляем как контекст. */
    private final Map<String, Turn> history = new ConcurrentHashMap<>();

    DirectorAssistant(ModelRouter models, Anonymizer anonymizer, SalesTools tools,
                      @Value("classpath:prompts/director-system.st") Resource prompt,
                      @Value("${prodom.timezone:Europe/Samara}") String timezone) {
        this.models = models;
        this.anonymizer = anonymizer;
        this.tools = tools;
        this.systemPrompt = read(prompt);
        this.zone = ZoneId.of(timezone);
    }

    /** Разовый вопрос без контекста. */
    public String ask(String question) {
        return askWithHistory(null, question);
    }

    /** Вопрос из Telegram: ключ беседы — chatId. */
    public String ask(long chatId, String question) {
        return askWithHistory(String.valueOf(chatId), question);
    }

    /** Вопрос из веб-чата: ключ беседы — session, который шлёт фронтенд. */
    public String ask(String sessionId, String question) {
        return askWithHistory(sessionId == null || sessionId.isBlank() ? null : sessionId, question);
    }

    private String askWithHistory(String key, String question) {
        return anonymizer.run(() -> {
            String userMessage;
            if (key == null) {
                userMessage = anonymizer.hide(question);
            } else {
                Turn previous = history.get(key);
                String hiddenQuestion = anonymizer.hide(question);
                if (previous == null) {
                    userMessage = hiddenQuestion;
                } else {
                    String hiddenPrevious = anonymizer.hide("Вопрос: " + previous.question() + "\nОтвет: " + previous.answer());
                    userMessage = "Предыдущий диалог (для понимания, о ком или о чём речь):\n" + hiddenPrevious
                            + "\n\nТекущий вопрос: " + hiddenQuestion;
                }
            }
            String answer = models.call(Purpose.ASSISTANT, client -> client.prompt()
                    .system(s -> s.text(systemPrompt)
                            .param("today", LocalDate.now(zone).toString())
                            .param("time", LocalTime.now(zone).format(DateTimeFormatter.ofPattern("HH:mm"))))
                    .user(userMessage)
                    .tools(tools)
                    .call()
                    .content());
            String restored = anonymizer.restore(answer);
            if (key != null) {
                history.put(key, new Turn(question, restored));
            }
            return restored;
        });
    }

    static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Turn(String question, String answer) { }
}
