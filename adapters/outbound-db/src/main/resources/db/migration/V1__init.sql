create sequence persons_id_seq
    start with 1
    increment by 1
    no minvalue
    no maxvalue
    cache 1;

create table persons
(
    id       INTEGER primary key default nextval('persons_id_seq'),
    name     VARCHAR(255) not null,
    dative   VARCHAR(255) not null,
    pwd_hash TEXT         not null,
    group_id INTEGER      not null,
    gender   BOOLEAN,
    username VARCHAR(255) not null
);

create sequence debts_id_seq
    start with 1
    increment by 1
    no minvalue
    no maxvalue
    cache 1;

create table debts
(
    id             BIGINT primary key default nextval('debts_id_seq'),
    lender         INTEGER      not null,
    obligor        INTEGER      not null,
    amount         BIGINT       not null,
    reason         VARCHAR(255) not null,
    created_at     BIGINT       not null,
    operation_type VARCHAR(255) not null,
    operation_id   BIGINT       not null,
    group_id       INTEGER      not null,
    foreign key (lender) references persons (id),
    foreign key (obligor) references persons (id)
);

create index idx_debts_group_id on debts (group_id);
create index idx_debts_group_id_transaction_id on debts (group_id, operation_id);
create index idx_persons_group_id on persons (group_id);

create sequence grp_password_id_seq
    start with 1
    increment by 1
    no minvalue
    no maxvalue
    cache 1;

create table group_passwords
(
    id       INTEGER primary key default nextval('grp_password_id_seq'),
    group_id INTEGER not null,
    password TEXT    not null
);

create sequence refresh_token_id_seq
    start with 1
    increment by 1
    no minvalue
    no maxvalue
    cache 1;

create table refresh_tokens
(
    id         INTEGER primary key default nextval('refresh_token_id_seq'),
    token_hash TEXT    not null,
    person_id  INTEGER not null,
    foreign key (person_id) references persons (id)
);

create sequence themes_id_seq start with 1 increment by 1;

create table themes
(
    id              INTEGER primary key default nextval('themes_id_seq'),
    primary_color   VARCHAR(7) not null,
    secondary_color VARCHAR(7) not null,
    on_primary      VARCHAR(7) not null,
    on_secondary    VARCHAR(7) not null,
    error_color     VARCHAR(7) not null,
    no_error        VARCHAR(7) not null
);