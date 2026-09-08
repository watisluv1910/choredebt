alter table chores
    add column aligned_weekdays VARCHAR(32);

update chores
set aligned_weekdays = aligned_weekday::text
where aligned_weekday is not null;
