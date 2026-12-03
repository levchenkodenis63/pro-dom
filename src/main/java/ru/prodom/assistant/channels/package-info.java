/**
 * Точка расширения: прямое подключение каналов без CRM-посредника.
 *
 * <p>Сейчас переписка и звонки приходят через Битрикс24 (коннекторы открытых линий и телефонии),
 * поэтому модуль пустой. Когда понадобится — реализации {@link ru.prodom.assistant.channels.ChannelPort}
 * для Telegram, Max или телефонии пишут взаимодействия в ядро через {@code CrmImportService}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Channels", allowedDependencies = "core")
package ru.prodom.assistant.channels;
