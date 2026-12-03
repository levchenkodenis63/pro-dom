package ru.prodom.assistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ИИ-помощник руководителя ProDom.
 *
 * <p>Модульный монолит (Spring Modulith). Каждый пакет первого уровня — отдельный модуль:
 * <ul>
 *   <li>{@code core} — собственное ядро данных: клиенты, сделки, взаимодействия, сотрудники, события;</li>
 *   <li>{@code crm} — порт CRM и адаптер Битрикс24;</li>
 *   <li>{@code channels} — точка расширения: прямое подключение мессенджеров и телефонии;</li>
 *   <li>{@code ai} — выбор модели, обезличивание, инструменты, ассистенты;</li>
 *   <li>{@code bot} — Telegram-бот;</li>
 *   <li>{@code web} — веб-приложение и REST API.</li>
 * </ul>
 * Типы в корне пакета модуля — его публичный API, подпакет {@code internal} — внутренности.
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
@ConfigurationPropertiesScan
public class AssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(AssistantApplication.class, args);
    }
}
