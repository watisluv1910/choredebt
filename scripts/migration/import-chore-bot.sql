\set ON_ERROR_STOP on

-- This file is invoked by import-chore-bot.sh after the legacy SQLite rows
-- have been copied into the four pg_temp staging tables below. All persistent
-- writes are INSERTs and only run when the psql variable "apply" is true.

CREATE TEMP TABLE import_parameters (
    target_group_id INTEGER NOT NULL,
    weekday_chore_id INTEGER NOT NULL,
    trash_chore_id INTEGER NOT NULL,
    dishes_chore_id INTEGER NOT NULL
) ON COMMIT DROP;

INSERT INTO import_parameters (
    target_group_id,
    weekday_chore_id,
    trash_chore_id,
    dishes_chore_id
)
VALUES (
    :'target_group_id'::INTEGER,
    :'weekday_chore_id'::INTEGER,
    :'trash_chore_id'::INTEGER,
    :'dishes_chore_id'::INTEGER
);

DO $$
DECLARE
    relation_name TEXT;
BEGIN
    FOREACH relation_name IN ARRAY ARRAY[
        'persons',
        'chores',
        'chore_responsibilities',
        'chore_events'
    ] LOOP
        IF to_regclass('public.' || relation_name) IS NULL THEN
            RAISE EXCEPTION 'Required ChoreDebt table "%" does not exist', relation_name;
        END IF;
    END LOOP;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'chores'
          AND column_name = 'aligned_weekdays'
    ) THEN
        RAISE EXCEPTION 'ChoreDebt schema is older than V4: chores.aligned_weekdays is missing';
    END IF;
END
$$;

DO $$
DECLARE
    target_id INTEGER := (SELECT target_group_id FROM import_parameters);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM persons WHERE group_id = target_id
    ) THEN
        RAISE EXCEPTION 'Target group % has no ChoreDebt people', target_id;
    END IF;
END
$$;

CREATE TEMP TABLE legacy_people ON COMMIT DROP AS
SELECT
    id,
    convert_from(decode(name_hex, 'hex'), 'UTF8') AS name,
    convert_from(decode(username_hex, 'hex'), 'UTF8') AS username,
    telegram_id,
    is_male
FROM legacy_people_stage;

CREATE TEMP TABLE legacy_chores ON COMMIT DROP AS
SELECT
    id,
    convert_from(decode(name_hex, 'hex'), 'UTF8') AS name,
    period,
    miss_price,
    punishable
FROM legacy_chores_stage;

CREATE TEMP TABLE legacy_responsibilities ON COMMIT DROP AS
SELECT
    chore_id,
    person_id,
    active,
    days_missed,
    CASE
        WHEN increment_date_hex IS NULL THEN NULL
        ELSE convert_from(decode(increment_date_hex, 'hex'), 'UTF8')
    END AS increment_date,
    punishment
FROM legacy_responsibilities_stage;

CREATE TEMP TABLE legacy_events ON COMMIT DROP AS
SELECT id, chore_id, person_id, date, late
FROM legacy_events_stage;

DO $$
DECLARE
    problem_count BIGINT;
    invalid_chores TEXT;
BEGIN
    SELECT string_agg(
        format(
            'id=%s, name=%L, period=%s, miss_price=%s',
            coalesce(id::TEXT, 'NULL'),
            name,
            coalesce(period::TEXT, 'NULL'),
            coalesce(miss_price::TEXT, 'NULL')
        ),
        '; ' ORDER BY id
    )
    INTO invalid_chores
    FROM legacy_chores
    WHERE id IS NULL
       OR id <= 0
       OR name IS NULL
       OR btrim(name) = ''
       OR length(name) > 255
       OR period IS NULL
       OR (
           period <= 0
           AND id NOT IN (
               (SELECT trash_chore_id FROM import_parameters),
               (SELECT dishes_chore_id FROM import_parameters)
           )
       )
       OR miss_price IS NULL
       OR miss_price <= 0;
    IF invalid_chores IS NOT NULL THEN
        RAISE EXCEPTION 'Legacy Chore contains invalid row(s): %', invalid_chores;
    END IF;

    SELECT count(*) INTO problem_count
    FROM legacy_responsibilities r
    LEFT JOIN legacy_chores c ON c.id = r.chore_id
    LEFT JOIN legacy_people p ON p.id = r.person_id
    WHERE c.id IS NULL OR p.id IS NULL OR r.days_missed < 0;
    IF problem_count > 0 THEN
        RAISE EXCEPTION 'Legacy Responsible contains % invalid or orphaned row(s)', problem_count;
    END IF;

    SELECT count(*) INTO problem_count
    FROM legacy_events e
    LEFT JOIN legacy_chores c ON c.id = e.chore_id
    LEFT JOIN legacy_people p ON p.id = e.person_id
    WHERE c.id IS NULL
       OR p.id IS NULL
       OR e.id <= 0
       OR e.date < 0
       OR e.late < 0;
    IF problem_count > 0 THEN
        RAISE EXCEPTION 'Legacy Events contains % invalid or orphaned row(s)', problem_count;
    END IF;

    SELECT count(*) INTO problem_count
    FROM (
        SELECT chore_id
        FROM legacy_events
        WHERE late IS NULL
        GROUP BY chore_id
        HAVING count(*) > 1
    ) duplicate_open;
    IF problem_count > 0 THEN
        RAISE EXCEPTION 'Legacy Events has multiple open events for % chore(s)', problem_count;
    END IF;
END
$$;

\if :discard_punishment
\echo
\echo 'WARNING: nonzero legacy Responsible.punishment values are not imported:'
SELECT
    count(*) FILTER (WHERE punishment <> 0) AS affected_rows,
    coalesce(sum(punishment) FILTER (WHERE punishment <> 0), 0) AS total_value
FROM legacy_responsibilities;
\else
DO $$
DECLARE
    affected_rows BIGINT;
BEGIN
    SELECT count(*) INTO affected_rows
    FROM legacy_responsibilities
    WHERE punishment <> 0;

    IF affected_rows > 0 THEN
        RAISE EXCEPTION
            'Legacy Responsible has % nonzero punishment value(s), which have no safe target. Nothing was changed; use --discard-punishment only after accounting for them separately',
            affected_rows;
    END IF;
END
$$;
\endif

CREATE TEMP TABLE referenced_legacy_people ON COMMIT DROP AS
SELECT DISTINCT person_id AS id FROM legacy_responsibilities
UNION
SELECT DISTINCT person_id AS id FROM legacy_events;

-- Identity matches are deliberately strict. The import never creates or
-- updates ChoreDebt people because credentials, dative names, and group
-- membership cannot be reconstructed safely from chore-bot.
CREATE TEMP TABLE person_identity_candidates ON COMMIT DROP AS
SELECT DISTINCT legacy_person_id, target_person_id, priority, method
FROM (
    SELECT lp.id AS legacy_person_id, p.id AS target_person_id, 1 AS priority, 'telegram id' AS method
    FROM legacy_people lp
    JOIN referenced_legacy_people rp ON rp.id = lp.id
    JOIN persons p
      ON p.group_id = :'target_group_id'::INTEGER
     AND lp.telegram_id IS NOT NULL
     AND p.telegram_user_id = lp.telegram_id

    UNION ALL

    SELECT lp.id, p.id, 2, 'telegram username'
    FROM legacy_people lp
    JOIN referenced_legacy_people rp ON rp.id = lp.id
    JOIN persons p
      ON p.group_id = :'target_group_id'::INTEGER
     AND nullif(lower(regexp_replace(btrim(lp.username), '^@', '')), '') =
         nullif(lower(regexp_replace(btrim(p.telegram_username), '^@', '')), '')

    UNION ALL

    SELECT lp.id, p.id, 3, 'account username'
    FROM legacy_people lp
    JOIN referenced_legacy_people rp ON rp.id = lp.id
    JOIN persons p
      ON p.group_id = :'target_group_id'::INTEGER
     AND nullif(lower(regexp_replace(btrim(lp.username), '^@', '')), '') =
         nullif(lower(regexp_replace(btrim(p.username), '^@', '')), '')
) candidates;

DO $$
DECLARE
    ambiguous_ids TEXT;
BEGIN
    SELECT string_agg(legacy_person_id::TEXT, ', ' ORDER BY legacy_person_id)
    INTO ambiguous_ids
    FROM (
        SELECT legacy_person_id
        FROM person_identity_candidates
        GROUP BY legacy_person_id
        HAVING count(DISTINCT target_person_id) > 1
    ) ambiguous;

    IF ambiguous_ids IS NOT NULL THEN
        RAISE EXCEPTION
            'Conflicting Telegram/account matches for legacy person id(s): %',
            ambiguous_ids;
    END IF;
END
$$;

CREATE TEMP TABLE person_map (
    legacy_person_id INTEGER PRIMARY KEY,
    target_person_id INTEGER NOT NULL UNIQUE,
    match_method TEXT NOT NULL
) ON COMMIT DROP;

INSERT INTO person_map (legacy_person_id, target_person_id, match_method)
SELECT
    legacy_person_id,
    min(target_person_id),
    (array_agg(method ORDER BY priority))[1]
FROM person_identity_candidates
GROUP BY legacy_person_id;

CREATE TEMP TABLE person_name_candidates ON COMMIT DROP AS
SELECT lp.id AS legacy_person_id, p.id AS target_person_id
FROM legacy_people lp
JOIN referenced_legacy_people rp ON rp.id = lp.id
JOIN persons p
  ON p.group_id = :'target_group_id'::INTEGER
 AND lower(btrim(p.name)) = lower(btrim(lp.name))
WHERE NOT EXISTS (
    SELECT 1 FROM person_map pm WHERE pm.legacy_person_id = lp.id
);

DO $$
DECLARE
    ambiguous_ids TEXT;
BEGIN
    SELECT string_agg(legacy_person_id::TEXT, ', ' ORDER BY legacy_person_id)
    INTO ambiguous_ids
    FROM (
        SELECT legacy_person_id
        FROM person_name_candidates
        GROUP BY legacy_person_id
        HAVING count(DISTINCT target_person_id) > 1
    ) ambiguous;

    IF ambiguous_ids IS NOT NULL THEN
        RAISE EXCEPTION 'Ambiguous name matches for legacy person id(s): %', ambiguous_ids;
    END IF;
END
$$;

INSERT INTO person_map (legacy_person_id, target_person_id, match_method)
SELECT legacy_person_id, min(target_person_id), 'display name'
FROM person_name_candidates
GROUP BY legacy_person_id;

DO $$
DECLARE
    missing_people TEXT;
    duplicate_targets TEXT;
BEGIN
    SELECT string_agg(
        format('%s (%s)', lp.id, lp.name),
        ', ' ORDER BY lp.id
    )
    INTO missing_people
    FROM referenced_legacy_people rp
    JOIN legacy_people lp ON lp.id = rp.id
    LEFT JOIN person_map pm ON pm.legacy_person_id = lp.id
    WHERE pm.legacy_person_id IS NULL;

    IF missing_people IS NOT NULL THEN
        RAISE EXCEPTION
            'No ChoreDebt person match for legacy people: %. Link Telegram or align usernames first',
            missing_people;
    END IF;

    SELECT string_agg(target_person_id::TEXT, ', ' ORDER BY target_person_id)
    INTO duplicate_targets
    FROM (
        SELECT target_person_id
        FROM person_map
        GROUP BY target_person_id
        HAVING count(*) > 1
    ) duplicate_mapping;

    IF duplicate_targets IS NOT NULL THEN
        RAISE EXCEPTION
            'Multiple legacy people map to ChoreDebt person id(s): %',
            duplicate_targets;
    END IF;
END
$$;

\echo
\echo 'Person mapping (review this before using --apply):'
SELECT
    lp.id AS legacy_id,
    lp.name AS legacy_name,
    lp.username AS legacy_username,
    pm.target_person_id AS choredebt_id,
    p.name AS choredebt_name,
    pm.match_method
FROM person_map pm
JOIN legacy_people lp ON lp.id = pm.legacy_person_id
JOIN persons p ON p.id = pm.target_person_id
ORDER BY lp.id;

CREATE TEMP TABLE chore_candidates ON COMMIT DROP AS
SELECT
    lc.id AS legacy_chore_id,
    CASE
        WHEN :'trash_chore_id'::INTEGER > 0
         AND lc.id = :'trash_chore_id'::INTEGER THEN 'trash'
        WHEN :'dishes_chore_id'::INTEGER > 0
         AND lc.id = :'dishes_chore_id'::INTEGER THEN 'dishes'
        ELSE 'legacy_' || lc.id
    END AS code,
    lc.name,
    CASE
        WHEN :'trash_chore_id'::INTEGER > 0
         AND lc.id = :'trash_chore_id'::INTEGER THEN 'CONTINUOUS'
        WHEN :'dishes_chore_id'::INTEGER > 0
         AND lc.id = :'dishes_chore_id'::INTEGER THEN 'CONTINUOUS'
        WHEN :'weekday_chore_id'::INTEGER > 0
         AND lc.id = :'weekday_chore_id'::INTEGER THEN 'WEEKDAY_ALIGNED'
        ELSE 'INTERVAL'
    END AS schedule_kind,
    CASE
        WHEN lc.id IN (:'trash_chore_id'::INTEGER, :'dishes_chore_id'::INTEGER) THEN 0
        ELSE lc.period
    END AS period_seconds,
    CASE
        WHEN :'weekday_chore_id'::INTEGER > 0
         AND lc.id = :'weekday_chore_id'::INTEGER THEN 1
        ELSE NULL
    END AS aligned_weekday,
    CASE
        WHEN :'weekday_chore_id'::INTEGER > 0
         AND lc.id = :'weekday_chore_id'::INTEGER THEN '1'
        ELSE NULL
    END AS aligned_weekdays,
    7 AS overdue_after_days,
    lc.miss_price,
    lc.punishable <> 0 AS punishable
FROM legacy_chores lc;

\echo
\echo 'Chore mapping (special IDs were derived from SQLite triggers):'
SELECT legacy_chore_id, name, code, schedule_kind, period_seconds
FROM chore_candidates
ORDER BY legacy_chore_id;

CREATE TEMP TABLE chore_conflicts ON COMMIT DROP AS
SELECT cc.legacy_chore_id, cc.code, c.id AS existing_chore_id, c.name AS existing_name
FROM chore_candidates cc
JOIN chores c
  ON c.group_id = :'target_group_id'::INTEGER
 AND c.code = cc.code;

\echo
\echo 'Existing ChoreDebt chore-code conflicts:'
SELECT * FROM chore_conflicts ORDER BY legacy_chore_id;

\if :skip_conflicts
\echo 'Conflicting chores and all of their responsibilities/events will be skipped'
\else
DO $$
DECLARE
    conflicts TEXT;
BEGIN
    SELECT string_agg(
        format('%s -> %s (existing id %s)', legacy_chore_id, code, existing_chore_id),
        ', ' ORDER BY legacy_chore_id
    )
    INTO conflicts
    FROM chore_conflicts;

    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION
            'Target chore codes already exist: %. Existing rows were not changed; review or use --skip-conflicts',
            conflicts;
    END IF;
END
$$;
\endif

CREATE TEMP TABLE chores_to_import ON COMMIT DROP AS
SELECT cc.*
FROM chore_candidates cc
LEFT JOIN chore_conflicts conflict USING (legacy_chore_id)
WHERE conflict.legacy_chore_id IS NULL;

\echo
\echo 'Import plan:'
SELECT
    (SELECT count(*) FROM legacy_people) AS source_people,
    (SELECT count(*) FROM person_map) AS mapped_referenced_people,
    (SELECT count(*) FROM legacy_chores) AS source_chores,
    (SELECT count(*) FROM chores_to_import) AS chores_to_insert,
    (SELECT count(*) FROM chore_conflicts) AS chores_to_skip,
    (
        SELECT count(*)
        FROM legacy_responsibilities r
        JOIN chores_to_import c ON c.legacy_chore_id = r.chore_id
    ) AS responsibilities_to_insert,
    (
        SELECT count(*)
        FROM legacy_events e
        JOIN chores_to_import c ON c.legacy_chore_id = e.chore_id
    ) AS events_to_insert;

\if :apply

CREATE TEMP TABLE inserted_chores (
    choredebt_chore_id BIGINT PRIMARY KEY,
    code TEXT NOT NULL UNIQUE
) ON COMMIT DROP;

WITH inserted AS (
    INSERT INTO chores (
        group_id,
        code,
        name,
        schedule_kind,
        period_seconds,
        aligned_weekday,
        aligned_weekdays,
        overdue_after_days,
        miss_price,
        punishable,
        penalty_enabled,
        penalty_amount_cents,
        archived
    )
    SELECT
        :'target_group_id'::INTEGER,
        code,
        name,
        schedule_kind,
        period_seconds,
        aligned_weekday,
        aligned_weekdays,
        overdue_after_days,
        miss_price,
        punishable,
        false,
        20000,
        false
    FROM chores_to_import
    ORDER BY legacy_chore_id
    ON CONFLICT (group_id, code) DO NOTHING
    RETURNING id, code
)
INSERT INTO inserted_chores (choredebt_chore_id, code)
SELECT id, code FROM inserted;

DO $$
BEGIN
    IF (SELECT count(*) FROM inserted_chores) <> (SELECT count(*) FROM chores_to_import) THEN
        RAISE EXCEPTION
            'A concurrent chore-code conflict occurred; the transaction was rolled back';
    END IF;
END
$$;

CREATE TEMP TABLE chore_map ON COMMIT DROP AS
SELECT c.legacy_chore_id, i.choredebt_chore_id
FROM chores_to_import c
JOIN inserted_chores i USING (code);

INSERT INTO chore_responsibilities (
    chore_id,
    person_id,
    active,
    days_missed,
    last_increment_date
)
SELECT
    cm.choredebt_chore_id,
    pm.target_person_id,
    r.active <> 0,
    r.days_missed,
    CASE
        WHEN r.increment_date IS NOT NULL
         AND pg_input_is_valid(left(r.increment_date, 10), 'date')
        THEN left(r.increment_date, 10)::DATE
        ELSE NULL
    END
FROM legacy_responsibilities r
JOIN chore_map cm ON cm.legacy_chore_id = r.chore_id
JOIN person_map pm ON pm.legacy_person_id = r.person_id
ON CONFLICT (chore_id, person_id) DO NOTHING;

-- In chore-bot, normal completions store completion time in Events.date and
-- elapsed duration in Events.late. The trash/dishes shortcuts instead store
-- the completion timestamp in Events.late and leave Events.date as assignment
-- time. Values that look like Unix timestamps use the latter interpretation.
INSERT INTO chore_events (
    chore_id,
    group_id,
    assigned_person_id,
    assigned_at,
    taken_by,
    completed_at,
    completed_by,
    late_seconds
)
SELECT
    cm.choredebt_chore_id,
    :'target_group_id'::INTEGER,
    pm.target_person_id,
    CASE
        WHEN e.late IS NULL THEN e.date
        WHEN e.late >= 1000000000 THEN e.date
        ELSE greatest(0, e.date - e.late)
    END,
    NULL,
    CASE
        WHEN e.late IS NULL THEN NULL
        WHEN e.late >= 1000000000 THEN e.late
        ELSE e.date
    END,
    CASE WHEN e.late IS NULL THEN NULL ELSE pm.target_person_id END,
    CASE
        WHEN e.late IS NULL THEN NULL
        WHEN e.late >= 1000000000 THEN greatest(0, e.late - e.date)
        ELSE e.late
    END
FROM legacy_events e
JOIN chore_map cm ON cm.legacy_chore_id = e.chore_id
JOIN person_map pm ON pm.legacy_person_id = e.person_id
ORDER BY e.id;

\echo
\echo 'Applied rows:'
SELECT
    (SELECT count(*) FROM inserted_chores) AS chores,
    (
        SELECT count(*)
        FROM chore_responsibilities r
        JOIN inserted_chores c ON c.choredebt_chore_id = r.chore_id
    ) AS responsibilities,
    (
        SELECT count(*)
        FROM chore_events e
        JOIN inserted_chores c ON c.choredebt_chore_id = e.chore_id
    ) AS events;

COMMIT;
\echo 'Import committed'

\else

ROLLBACK;
\echo
\echo 'Dry run complete: no persistent ChoreDebt rows or sequences were changed'
\echo 'Run again with --apply after reviewing the person mapping and import plan'

\endif
