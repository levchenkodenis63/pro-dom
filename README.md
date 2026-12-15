# ProDom Assistant

ИИ-помощник руководителя отдела продаж ProDom. Каркас проекта по документу «Архитектура» (ProDom-архитектура.pdf).

Java 17 · Spring Boot · Spring Modulith · Spring AI · PostgreSQL · Flyway.

> **Важно.** Каркас написан без сборки: в среде, где он создавался, не было доступа к Maven Central.
> Первым делом откройте проект в IDEA, выполните `mvn verify` и поправьте то, что не соберётся
> (чаще всего — расхождения API между версиями Spring AI). Версии в `pom.xml` стоит сразу обновить до актуальных.

## Переписки менеджеров в Битрикс24

[ProDom Bridge](bridge/README.md) запускается отдельно и передаёт новые сообщения из выбранных чатов рабочих аккаунтов Telegram в ленту контакта Битрикс24. В комплекте есть панель подключения и отчёты CSV. Для локального демо с вымышленными данными выполните `cd bridge && npm run demo` с Node.js 24.12+. Настройки и бот сервиса отделены от бота ассистента.

## Модули

Модульный монолит: один деплой, но модули изолированы. Типы в корне пакета модуля — его публичный API,
подпакет `internal` — внутренности. Границы проверяет тест `ModularityTests`.

| Пакет | Что делает | Зависит от |
|---|---|---|
| `core` | Своё ядро данных: клиенты, сделки, взаимодействия, сотрудники. Запись — `CrmImportService`, чтение — `SalesQueries`, события — `CoreEvents` | — |
| `crm` | Порт `CrmPort`, синхронизация `CrmSyncJob`, адаптер Битрикс24 (`crm.bitrix`) | core |
| `channels` | Точка расширения: прямое подключение мессенджеров и телефонии (пока пусто) | core |
| `ai` | `ModelRouter` (выбор модели + запасная), `Anonymizer`, `SalesTools`, `DirectorAssistant`, вердикты по клиентам, утренняя сводка | core |
| `bot` | Telegram-бот: вопросы ассистенту, `/digest`, утренняя рассылка | ai |
| `web` | REST API + веб-приложение (интерфейс из демо в `resources/static`) | core, ai |

### Как данные идут по системе

1. Битрикс24 шлёт вебхук → `BitrixWebhookController` → `CrmSyncJob.syncNow()`. Плюс страховочная синхронизация раз в 5 минут.
2. `BitrixAdapter` переводит данные Битрикса в `ImportCommands` → `CrmImportService` пишет в ядро и публикует события.
3. `VerdictService` ловит `InteractionRecorded` / `DealStageChanged` / `DealStalled` и пересчитывает вердикт по клиенту.
4. Руководитель спрашивает в боте или веб-приложении → `DirectorAssistant` → модель сама вызывает `SalesTools` → ответ.

### Как добавить новую функцию

- **Новый ассистент** (например, подсказки менеджеру): класс в `ai` по образцу `DirectorAssistant` + промпт в `resources/prompts` + свой набор инструментов.
- **Реакция на событие**: метод с `@ApplicationModuleListener` на событие из `CoreEvents`. Существующий код не трогается.
- **Другая CRM**: новая реализация `CrmPort` вместо `BitrixAdapter`.
- **Прямой канал** (Telegram, Max, телефония): реализация `ChannelPort` в модуле `channels`.

## Запуск локально

```bash
docker run -d --name prodom-db -e POSTGRES_DB=prodom -e POSTGRES_USER=prodom -e POSTGRES_PASSWORD=prodom -p 5432:5432 postgres:16
cp .env.example .env   # заполнить ключи
mvn spring-boot:run
```

Веб-приложение: http://localhost:8080 (логин из `WEB_ADMIN_USER`, по умолчанию пароль `change-me` — обязательно поменять).

Переключить модель без перезапуска (только администратор):

```bash
curl -u admin:... -X PUT localhost:8080/api/admin/models/ASSISTANT -H 'Content-Type: application/json' -d '{"provider":"russian"}'
```

## Деплой

`docker compose up -d --build` на ВМ в РФ (Yandex Cloud или Selectel, 2 vCPU / 4 ГБ). Наружу — через reverse proxy с HTTPS.

## Что доделать (по плану работ)

Этап 2 — данные:
- [ ] Заполнить `prodom.bitrix.stage-mapping` по реальной воронке.
- [ ] Расшифровки звонков: откуда их брать (зависит от ПО для звонков) — `BitrixAdapter.toInteraction`.
- [ ] Сообщения открытых линий целиком (`imopenlines.session.history.get`), различать Telegram и Max.
- [ ] Хранить отметку последней синхронизации в БД.

Этап 3 — ИИ и интерфейсы:
- [ ] Проверить промпты на списке вопросов для приёмки; сравнить 2–3 модели.
- [ ] Схлопывать частые события в `VerdictService` (не пересчитывать вердикт на каждое сообщение).
- [ ] Время первого ответа менеджера в `SalesQueries.stats`.
- [ ] Перевести фронтенд из `static/index.html` с демо-данных на `/api/**`.
- [ ] Кнопка «неверный ответ» в боте и веб-приложении, журнал вопросов и ответов.
