/**
 * Модуль CRM: порт {@link ru.prodom.assistant.crm.CrmPort} и его реализации.
 *
 * <p>Сейчас реализация одна — Битрикс24 ({@code crm.bitrix}). Замена CRM = новая реализация порта,
 * остальные модули не меняются. {@link ru.prodom.assistant.crm.CrmSyncJob} переносит данные из порта в ядро.
 */
@org.springframework.modulith.ApplicationModule(displayName = "CRM", allowedDependencies = "core")
package ru.prodom.assistant.crm;
