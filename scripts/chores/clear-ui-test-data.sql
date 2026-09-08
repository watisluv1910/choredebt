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

commit;

\echo 'Removed chore UI test data from group' :seed_group_id
