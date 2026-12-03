package ru.prodom.assistant.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;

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

    DirectorAssistant(ModelRouter models, Anonymizer anonymizer, SalesTools tools,
                      @Value("classpath:prompts/director-system.st") Resource prompt,
                      @Value("${prodom.timezone:Europe/Samara}") String timezone) {
        this.models = models;
        this.anonymizer = anonymizer;
        this.tools = tools;
        this.systemPrompt = read(prompt);
        this.zone = ZoneId.of(timezone);
    }

    public String ask(String question) {
        return anonymizer.run(() -> {
            String hidden = anonymizer.hide(question);
            String answer = models.call(Purpose.ASSISTANT, client -> client.prompt()
                    .system(s -> s.text(systemPrompt).param("today", LocalDate.now(zone).toString()))
                    .user(hidden)
                    .tools(tools)
                    .call()
                    .content());
            return anonymizer.restore(answer);
        });
    }

    static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
