create sequence debt_operation_id_seq;
create sequence group_id_seq;

do $$
declare
    m bigint;
begin
    select max(operation_id) into m from debts;
    if m is null then
        perform setval('debt_operation_id_seq', 1, false);
    else
        perform setval('debt_operation_id_seq', m, true);
    end if;

    select max(v) into m from (
        select max(group_id) as v from persons
        union all
        select max(group_id) from group_passwords
        union all
        select max(group_id) from group_chore_settings
    ) s;
    if m is null then
        perform setval('group_id_seq', 1, false);
    else
        perform setval('group_id_seq', m, true);
    end if;
end
$$;
