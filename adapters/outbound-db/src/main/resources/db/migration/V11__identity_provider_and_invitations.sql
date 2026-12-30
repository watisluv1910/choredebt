alter table persons
    add column identity_subject VARCHAR(255);

alter table persons
    alter column pwd_hash drop not null;

create unique index ux_persons_identity_subject
    on persons (identity_subject)
    where identity_subject is not null;

create table group_invitations
(
    group_id   INTEGER primary key,
    token      VARCHAR(64) not null unique,
    created_by INTEGER     not null references persons (id),
    expires_at BIGINT      not null
);

drop table refresh_tokens;
drop sequence refresh_token_id_seq;

drop table group_passwords;
drop sequence grp_password_id_seq;
