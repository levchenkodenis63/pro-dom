-- Полные данные сделки для ассистента: сумма, валюта, сроки, источник, комментарий,
-- и последняя активность по версии Битрикса (отдельно от ядрового last_activity_at).
alter table deal
    add column opportunity             double precision,
    add column currency                varchar(8),
    add column begin_date              timestamptz,
    add column close_date              timestamptz,
    add column source_id               varchar(64),
    add column source_description      varchar(500),
    add column comments                text,
    add column bitrix_last_activity_at timestamptz;
