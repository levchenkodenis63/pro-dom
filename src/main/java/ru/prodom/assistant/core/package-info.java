/**
 * Ядро: собственная модель данных системы.
 *
 * <p>ИИ и интерфейсы работают только с ядром и не знают, откуда пришли данные (Битрикс24,
 * другая CRM или прямое подключение каналов). Источники пишут в ядро через {@link ru.prodom.assistant.core.CrmImportService},
 * читают — через {@link ru.prodom.assistant.core.SalesQueries}. Изменения публикуются событиями.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Core")
package ru.prodom.assistant.core;
