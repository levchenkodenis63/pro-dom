-- Точка последней успешной синхронизации с CRM (одна строка). Переживает рестарт сервера.
-- Начальное значение — 90 дней назад, как было в CrmSyncJob до переноса в БД.
create table sync_state (
    id           integer primary key,
    last_sync_at timestamptz not null
);

insert into sync_state (id, last_sync_at) values (1, now() - interval '90 days');
