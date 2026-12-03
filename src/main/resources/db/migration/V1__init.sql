-- Ядро
create table employee (
    id          uuid primary key,
    external_id varchar(64) unique,
    name        varchar(255) not null,
    active      boolean not null default true
);

create table client (
    id          uuid primary key,
    external_id varchar(64) unique,
    name        varchar(255) not null,
    phone       varchar(64),
    about       varchar(1000),
    manager_id  uuid references employee (id),
    created_at  timestamptz not null
);
create index client_name_idx on client (lower(name));

create table deal (
    id               uuid primary key,
    external_id      varchar(64) unique,
    title            varchar(500),
    client_id        uuid not null references client (id),
    manager_id       uuid references employee (id),
    stage            varchar(32) not null,
    stage_changed_at timestamptz not null,
    last_activity_at timestamptz
);
create index deal_stage_idx on deal (stage);
create index deal_client_idx on deal (client_id);

create table interaction (
    id           uuid primary key,
    external_id  varchar(128) unique,
    client_id    uuid not null references client (id),
    deal_id      uuid references deal (id),
    employee_id  uuid references employee (id),
    channel      varchar(32) not null,
    direction    varchar(16) not null,
    occurred_at  timestamptz not null,
    content      text,
    duration_sec integer
);
create index interaction_client_time_idx on interaction (client_id, occurred_at desc);

-- ИИ
create table client_verdict (
    client_id      uuid primary key references client (id),
    status         varchar(32) not null,
    verdict        text,
    recommendation text,
    updated_at     timestamptz not null
);

create table app_setting (
    setting_key   varchar(128) primary key,
    setting_value varchar(1000)
);

-- Журнал событий Spring Modulith (схема для spring-modulith-jpa 1.x; при обновлении версии сверить)
create table event_publication (
    id               uuid primary key,
    listener_id      text not null,
    event_type       text not null,
    serialized_event text not null,
    publication_date timestamptz not null,
    completion_date  timestamptz
);
create index event_publication_incomplete_idx on event_publication (completion_date);
