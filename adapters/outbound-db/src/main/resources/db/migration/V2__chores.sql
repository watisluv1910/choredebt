alter table persons
    add column telegram_user_id BIGINT;
alter table persons
    add column telegram_username VARCHAR(255);

create unique index idx_persons_telegram_user_id
    on persons (telegram_user_id)
    where telegram_user_id is not null;

create sequence chores_id_seq start with 1 increment by 1;

create table chores
(
    id                   BIGINT primary key    default nextval('chores_id_seq'),
    group_id             INTEGER      not null,
    code                 VARCHAR(32)  not null,
    name                 VARCHAR(255) not null,
    schedule_kind        VARCHAR(32)  not null,
    period_seconds       BIGINT       not null,
    aligned_weekday      INTEGER,
    overdue_after_days   INTEGER      not null,
    miss_price           INTEGER      not null,
    punishable           BOOLEAN      not null default true,
    penalty_enabled      BOOLEAN      not null default false,
    penalty_amount_cents BIGINT       not null default 20000,
    archived             BOOLEAN      not null default false
);

create unique index uq_chores_group_code on chores (group_id, code);

create table chore_responsibilities
(
    chore_id            BIGINT  not null references chores (id) on delete cascade,
    person_id           INTEGER not null references persons (id) on delete cascade,
    active              BOOLEAN not null,
    days_missed         INTEGER not null default 0,
    last_increment_date DATE,
    primary key (chore_id, person_id)
);

create sequence chore_events_id_seq start with 1 increment by 1;

create table chore_events
(
    id                 BIGINT primary key default nextval('chore_events_id_seq'),
    chore_id           BIGINT  not null references chores (id) on delete cascade,
    group_id           INTEGER not null,
    assigned_person_id INTEGER not null references persons (id),
    assigned_at        BIGINT  not null,
    taken_by           INTEGER references persons (id),
    completed_at       BIGINT,
    completed_by       INTEGER references persons (id),
    late_seconds       BIGINT
);

create unique index uq_chore_events_one_open
    on chore_events (chore_id)
    where completed_at is null;

create index idx_chore_events_group_open on chore_events (group_id, completed_at);

create table group_chore_settings
(
    group_id                 INTEGER primary key,
    timezone                 VARCHAR(64) not null default 'Europe/Moscow',
    reminder_hour            INTEGER     not null default 9,
    telegram_group_chat_id   BIGINT,
    penalty_enabled          BOOLEAN     not null default false,
    last_reminder_local_date DATE
);

create table telegram_link_codes
(
    code       VARCHAR(16) primary key,
    person_id  INTEGER not null references persons (id) on delete cascade,
    expires_at BIGINT  not null
);

create index idx_telegram_link_codes_person on telegram_link_codes (person_id);
