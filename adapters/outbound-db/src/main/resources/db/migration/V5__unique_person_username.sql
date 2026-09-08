do $$
declare
    duplicate_usernames TEXT;
begin
    select string_agg(
        format('%s (%s rows)', username, duplicate_count),
        ', ' order by username
    )
    into duplicate_usernames
    from (
        select username, count(*) as duplicate_count
        from persons
        where username <> ''
        group by username
        having count(*) > 1
    ) duplicates;

    if duplicate_usernames is not null then
        raise exception using
            message = 'Cannot enforce unique persons.username; duplicate accounts exist: ' || duplicate_usernames,
            hint = 'Resolve the duplicate accounts manually, or reset the volume if this is a disposable test database';
    end if;
end
$$;

create unique index ux_persons_username_nonempty
    on persons (username)
    where username <> '';
