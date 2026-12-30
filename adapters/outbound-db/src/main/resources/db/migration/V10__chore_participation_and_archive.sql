alter table chore_responsibilities
    add column paused BOOLEAN not null default false;

update chore_responsibilities r
set paused = true
from persons p
where p.id = r.person_id
  and not p.chores_active
  and not r.active;

delete
from chore_events e
using chores c
where c.id = e.chore_id
  and c.archived
  and e.completed_at is null;

create index idx_chore_events_chore_assigned on chore_events (chore_id, assigned_at);

insert into group_chore_settings (group_id)
select distinct group_id
from chores
on conflict do nothing;
