\set ON_ERROR_STOP on

create temp view legacy_accounts as
select id,
       md5('choredebt-person-' || id)::uuid::text as subject,
       lower(username)                            as username,
       name,
       pwd_hash like '$argon2id$v=19$%'           as has_password,
       split_part(pwd_hash, '$', 4)               as parameters,
       split_part(pwd_hash, '$', 5)               as salt,
       split_part(pwd_hash, '$', 6)               as hash
from persons
where identity_subject is null
  and username <> '';

\if :report
select id, username, name, case when has_password then 'kept' else 'must be reset' end as password
from legacy_accounts
order by id;

select username as conflicting_username, count(*) as people
from (
    select username from legacy_accounts
    union all
    select lower(username) from persons where identity_subject is not null
) usernames
group by username
having count(*) > 1;
\endif

\if :export
\pset tuples_only on
\pset format unaligned
-- Keycloak compares base64 as text, so the padding dropped by the PHC format has to come back.
select jsonb_build_object(
    'ifResourceExists', 'SKIP',
    'users', coalesce(jsonb_agg(
        jsonb_build_object(
            'id', subject,
            'username', username,
            'firstName', name,
            'enabled', true,
            'credentials', case when has_password then jsonb_build_array(jsonb_build_object(
                'type', 'password',
                'secretData', jsonb_build_object(
                    'value', rpad(hash, (length(hash) + 3) / 4 * 4, '='),
                    'salt', rpad(salt, (length(salt) + 3) / 4 * 4, '='),
                    'additionalParameters', '{}'::jsonb
                )::text,
                'credentialData', jsonb_build_object(
                    'algorithm', 'argon2',
                    'hashIterations', substring(parameters from 't=(\d+)')::int,
                    'additionalParameters', jsonb_build_object(
                        'type', jsonb_build_array('id'),
                        'version', jsonb_build_array('1.3'),
                        'hashLength', jsonb_build_array('32'),
                        'memory', jsonb_build_array(substring(parameters from 'm=(\d+)')),
                        'parallelism', jsonb_build_array(substring(parameters from 'p=(\d+)'))
                    )
                )::text
            )) else '[]'::jsonb end,
            'requiredActions', case when has_password then '[]'::jsonb else '["UPDATE_PASSWORD"]'::jsonb end
        ) order by id
    ), '[]'::jsonb)
)
from legacy_accounts;
\endif

\if :link
with imported as (
    select item ->> 'id' as subject
    from jsonb_array_elements(:'result'::jsonb -> 'results') item
)
update persons p
set identity_subject = a.subject
from legacy_accounts a
where a.id = p.id
  and a.subject in (select subject from imported);

select count(*) filter (where identity_subject is not null) as linked,
       count(*) filter (where identity_subject is null)     as not_linked
from persons
where username <> '';

select exists (select 1 from legacy_accounts) as unlinked \gset
\if :unlinked
\echo 'Keycloak already had these usernames. Delete the accounts in its console and repeat:'
select id, username, name
from legacy_accounts
order by id;
\endif
\endif
