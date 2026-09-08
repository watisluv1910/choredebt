\set ON_ERROR_STOP on

\if :{?person_id}
\else
  \echo 'person_id is required'
  \quit 2
\endif

begin;

select exists(select 1 from persons where id = :person_id) as seed_person_exists
\gset

\if :seed_person_exists
\else
  \echo 'No person found for person_id=' :person_id
  rollback;
  \quit 2
\endif

select group_id as seed_group_id
from persons
where id = :person_id
\gset

delete from chores
where group_id = :seed_group_id
  and code in ('ui_test_normal', 'ui_test_warning', 'ui_test_overdue');

insert into chores (
    group_id,
    code,
    name,
    schedule_kind,
    period_seconds,
    aligned_weekday,
    overdue_after_days,
    miss_price,
    punishable,
    penalty_enabled,
    penalty_amount_cents,
    archived
)
values
    (:seed_group_id, 'ui_test_normal',  'UI-тест: обычное дело',     'INTERVAL', 604800, null, 7, 7, true, false, 20000, false),
    (:seed_group_id, 'ui_test_warning', 'UI-тест: скоро просрочено', 'INTERVAL', 604800, null, 7, 7, true, false, 20000, false),
    (:seed_group_id, 'ui_test_overdue', 'UI-тест: просрочено',       'INTERVAL', 604800, null, 7, 7, true, false, 20000, false);

insert into chore_responsibilities (chore_id, person_id, active, days_missed, last_increment_date)
select
    chore.id,
    person.id,
    person.chores_active and case
        when person.id = :person_id then true
        else mod(dense_rank() over (order by person.id), 2) = 0
    end,
    case when chore.code = 'ui_test_overdue' then 2 else 0 end,
    case when chore.code = 'ui_test_overdue' then current_date end
from chores chore
cross join persons person
where chore.group_id = :seed_group_id
  and chore.code in ('ui_test_normal', 'ui_test_warning', 'ui_test_overdue')
  and person.group_id = :seed_group_id;

insert into chore_events (chore_id, group_id, assigned_person_id, assigned_at)
select
    id,
    group_id,
    :person_id,
    extract(epoch from now() -
        case code
            when 'ui_test_normal' then interval '1 day'
            when 'ui_test_warning' then interval '5 days'
            when 'ui_test_overdue' then interval '9 days'
        end
    )::bigint
from chores
where group_id = :seed_group_id
  and code in ('ui_test_normal', 'ui_test_warning', 'ui_test_overdue');

commit;

\echo 'Seeded NORMAL, WARNING, and OVERDUE chores for group' :seed_group_id
