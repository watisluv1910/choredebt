create sequence personal_records_id_seq start with 1 increment by 1;

create table personal_records
(
    id          BIGINT primary key    default nextval('personal_records_id_seq'),
    person_id   INTEGER      not null references persons (id) on delete cascade,
    record_type VARCHAR(16)  not null,
    amount      BIGINT       not null check (amount > 0),
    category    VARCHAR(40)  not null,
    note        VARCHAR(255) not null default '',
    record_date DATE         not null
);

create index idx_personal_records_person_date on personal_records (person_id, record_date);
