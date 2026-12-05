-- Пользователи Telegram-бота: username — ключ (приглашение), chat_id заполняется при первом входе.
create table telegram_user (
    username   varchar(128) primary key,
    chat_id    bigint unique,
    role       varchar(16) not null default 'DIRECTOR',
    active     boolean      not null default true,
    created_at timestamptz  not null
);
