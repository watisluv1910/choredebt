create table chore_penalty_ledger
(
    event_id   BIGINT not null references chore_events (id) on delete cascade,
    local_date DATE   not null,
    primary key (event_id, local_date)
);
