create table push_subscriptions
(
    endpoint   VARCHAR(2048) primary key,
    person_id  INTEGER      not null references persons (id) on delete cascade,
    public_key VARCHAR(255) not null,
    secret     VARCHAR(255) not null
);

create index idx_push_subscriptions_person on push_subscriptions (person_id);
