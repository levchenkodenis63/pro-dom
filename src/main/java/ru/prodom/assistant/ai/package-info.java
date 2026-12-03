/**
 * Модуль ИИ.
 *
 * <ul>
 *   <li>{@link ru.prodom.assistant.ai.ModelRouter} — выбор модели по назначению, запасная модель при сбое;</li>
 *   <li>{@link ru.prodom.assistant.ai.Anonymizer} — замена имён, телефонов и e-mail на метки перед отправкой в модель;</li>
 *   <li>{@code SalesTools} — инструменты, через которые модель сама достаёт факты из ядра;</li>
 *   <li>ассистенты: {@link ru.prodom.assistant.ai.DirectorAssistant} (сейчас), дальше — подсказки менеджеру и т.д.
 *       Новый ассистент = свой системный промпт + набор инструментов поверх того же ядра.</li>
 * </ul>
 */
@org.springframework.modulith.ApplicationModule(displayName = "AI", allowedDependencies = "core")
package ru.prodom.assistant.ai;
