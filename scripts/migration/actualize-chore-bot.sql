\set ON_ERROR_STOP on

-- Catch-up from a later chore-bot SQLite dump into an existing ChoreDebt
-- group. Matching chores are identified by generated code (trash, dishes,
-- legacy_<id>). Existing ChoreDebt rows are not deleted. People are never
-- created. Invoked by actualize-chore-bot.sh after the four staging COPY
-- tables have been loaded. Persistent writes run only when "apply" is true.

CREATE TEMP TABLE import_parameters (
    target_group_id INTEGER NOT NULL,
    weekday_chore_id INTEGER NOT NULL,
    trash_chore_id INTEGER NOT NULL,
    dishes_chore_id INTEGER NOT NULL,
    open_match_window_seconds BIGINT NOT NULL
) ON COMMIT DROP;

INSERT INTO import_parameters (
    target_group_id,
    weekday_chore_id,
    trash_chore_id,
    dishes_chore_id,
    open_match_window_seconds
)
VALUES (
    :'target_group_id'::INTEGER,
    :'weekday_chore_id'::INTEGER,
    :'trash_chore_id'::INTEGER,
    :'dishes_chore_id'::INTEGER,
    259200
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
SELECT
    cc.legacy_chore_id,
    cc.name AS sqlite_name,
    cc.code,
    cc.schedule_kind,
    c.id AS choredebt_id,
    c.name AS choredebt_name,
    CASE
        WHEN c.id IS NULL THEN 'insert'
        ELSE 'reuse'
    END AS action
FROM chore_candidates cc
LEFT JOIN chores c
  ON c.group_id = :'target_group_id'::INTEGER
 AND c.code = cc.code
ORDER BY cc.legacy_chore_id;

\echo
\echo 'Name mismatches on reused chore codes (ChoreDebt names are left unchanged):'
SELECT
    cc.code,
    cc.name AS sqlite_name,
    c.name AS choredebt_name,
    c.id AS choredebt_id
FROM chore_candidates cc
JOIN chores c
  ON c.group_id = :'target_group_id'::INTEGER
 AND c.code = cc.code
WHERE lower(btrim(cc.name)) <> lower(btrim(c.name))
ORDER BY cc.code;

\if :apply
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
        cc.code,
        cc.name,
        cc.schedule_kind,
        cc.period_seconds,
        cc.aligned_weekday,
        cc.aligned_weekdays,
        cc.overdue_after_days,
        cc.miss_price,
        cc.punishable,
        false,
        20000,
        false
    FROM chore_candidates cc
    WHERE NOT EXISTS (
        SELECT 1
        FROM chores c
        WHERE c.group_id = :'target_group_id'::INTEGER
          AND c.code = cc.code
    )
    ORDER BY cc.legacy_chore_id
    ON CONFLICT (group_id, code) DO NOTHING
    RETURNING id, code
)
SELECT count(*) AS chores_inserted FROM inserted;
\endif

CREATE TEMP TABLE chore_map ON COMMIT DROP AS
SELECT
    cc.legacy_chore_id,
    cc.code,
    c.id AS choredebt_chore_id
FROM chore_candidates cc
LEFT JOIN chores c
  ON c.group_id = :'target_group_id'::INTEGER
 AND c.code = cc.code;

\if :apply
DO $$
DECLARE
    missing TEXT;
BEGIN
    SELECT string_agg(code, ', ' ORDER BY legacy_chore_id)
    INTO missing
    FROM chore_map
    WHERE choredebt_chore_id IS NULL;

    IF missing IS NOT NULL THEN
        RAISE EXCEPTION
            'Chore codes were not present after insert: %. The transaction was rolled back',
            missing;
    END IF;
END
$$;
\endif

CREATE TEMP TABLE sqlite_increment_dates ON COMMIT DROP AS
SELECT
    r.chore_id AS legacy_chore_id,
    r.person_id AS legacy_person_id,
    r.active <> 0 AS active,
    r.days_missed,
    CASE
        WHEN r.increment_date IS NOT NULL
         AND pg_input_is_valid(left(r.increment_date, 10), 'date')
        THEN left(r.increment_date, 10)::DATE
        ELSE NULL
    END AS last_increment_date
FROM legacy_responsibilities r;

CREATE TEMP TABLE mapped_responsibilities ON COMMIT DROP AS
SELECT
    sid.legacy_chore_id,
    sid.legacy_person_id,
    cm.choredebt_chore_id,
    pm.target_person_id,
    sid.active,
    sid.days_missed,
    sid.last_increment_date
FROM sqlite_increment_dates sid
JOIN chore_map cm ON cm.legacy_chore_id = sid.legacy_chore_id
JOIN person_map pm ON pm.legacy_person_id = sid.legacy_person_id;

CREATE TEMP TABLE mapped_events ON COMMIT DROP AS
SELECT
    e.id AS legacy_event_id,
    e.chore_id AS legacy_chore_id,
    cm.code,
    cm.choredebt_chore_id,
    pm.target_person_id,
    CASE
        WHEN e.late IS NULL THEN e.date
        WHEN e.late >= 1000000000 THEN e.date
        ELSE greatest(0, e.date - e.late)
    END AS assigned_at,
    CASE
        WHEN e.late IS NULL THEN NULL
        WHEN e.late >= 1000000000 THEN e.late
        ELSE e.date
    END AS completed_at,
    CASE WHEN e.late IS NULL THEN NULL ELSE pm.target_person_id END AS completed_by,
    CASE
        WHEN e.late IS NULL THEN NULL
        WHEN e.late >= 1000000000 THEN greatest(0, e.late - e.date)
        ELSE e.late
    END AS late_seconds
FROM legacy_events e
JOIN chore_map cm ON cm.legacy_chore_id = e.chore_id
JOIN person_map pm ON pm.legacy_person_id = e.person_id;

CREATE TEMP TABLE events_already_present ON COMMIT DROP AS
SELECT DISTINCT me.legacy_event_id
FROM mapped_events me
JOIN chore_events ce
  ON ce.chore_id = me.choredebt_chore_id
 AND ce.assigned_person_id = me.target_person_id
 AND ce.assigned_at = me.assigned_at
 AND ce.completed_at IS NOT DISTINCT FROM me.completed_at
WHERE me.choredebt_chore_id IS NOT NULL

UNION

SELECT DISTINCT me.legacy_event_id
FROM mapped_events me
JOIN chore_events ce
  ON ce.chore_id = me.choredebt_chore_id
 AND ce.assigned_person_id = me.target_person_id
 AND me.completed_at IS NOT NULL
 AND ce.completed_at IS NOT DISTINCT FROM me.completed_at
WHERE me.choredebt_chore_id IS NOT NULL;

CREATE TEMP TABLE events_completing_open ON COMMIT DROP AS
SELECT DISTINCT ON (open_ce.id)
    open_ce.id AS choredebt_event_id,
    me.legacy_event_id,
    me.completed_at,
    me.completed_by,
    me.late_seconds,
    me.code,
    me.target_person_id
FROM mapped_events me
JOIN chore_events open_ce
  ON open_ce.chore_id = me.choredebt_chore_id
 AND open_ce.completed_at IS NULL
 AND open_ce.assigned_person_id = me.target_person_id
WHERE me.choredebt_chore_id IS NOT NULL
  AND me.completed_at IS NOT NULL
  AND me.completed_at >= open_ce.assigned_at
  AND abs(me.assigned_at - open_ce.assigned_at) <=
      (SELECT open_match_window_seconds FROM import_parameters)
  AND NOT EXISTS (
      SELECT 1
      FROM events_already_present p
      WHERE p.legacy_event_id = me.legacy_event_id
  )
ORDER BY
    open_ce.id,
    abs(me.assigned_at - open_ce.assigned_at),
    me.completed_at,
    me.legacy_event_id;

CREATE TEMP TABLE events_to_insert ON COMMIT DROP AS
SELECT me.*
FROM mapped_events me
WHERE me.choredebt_chore_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM events_already_present p WHERE p.legacy_event_id = me.legacy_event_id
  )
  AND NOT EXISTS (
      SELECT 1 FROM events_completing_open c WHERE c.legacy_event_id = me.legacy_event_id
  )
  AND NOT (
      me.completed_at IS NULL
      AND EXISTS (
          SELECT 1 FROM chores c WHERE c.id = me.choredebt_chore_id AND c.archived
      )
  )
  AND NOT (
      me.completed_at IS NULL
      AND EXISTS (
          SELECT 1
          FROM chore_events ce
          WHERE ce.chore_id = me.choredebt_chore_id
            AND ce.completed_at IS NULL
            AND NOT EXISTS (
                SELECT 1
                FROM events_completing_open eco
                WHERE eco.choredebt_event_id = ce.id
            )
      )
  );

CREATE TEMP TABLE open_events_skipped ON COMMIT DROP AS
SELECT
    me.legacy_event_id,
    me.code,
    me.target_person_id AS sqlite_person_id,
    open_ce.assigned_person_id AS choredebt_person_id,
    me.assigned_at AS sqlite_assigned_at,
    open_ce.assigned_at AS choredebt_assigned_at
FROM mapped_events me
JOIN chore_events open_ce
  ON open_ce.chore_id = me.choredebt_chore_id
 AND open_ce.completed_at IS NULL
WHERE me.choredebt_chore_id IS NOT NULL
  AND me.completed_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM events_already_present p WHERE p.legacy_event_id = me.legacy_event_id
  )
  AND NOT EXISTS (
      SELECT 1
      FROM events_completing_open eco
      WHERE eco.choredebt_event_id = open_ce.id
  );

\echo
\echo 'Responsibility plan:'
SELECT
    count(*) FILTER (WHERE cr.chore_id IS NULL) AS rows_to_insert,
    count(*) FILTER (
        WHERE cr.chore_id IS NOT NULL
          AND (
              cr.days_missed IS DISTINCT FROM greatest(cr.days_missed, mr.days_missed)
              OR cr.last_increment_date IS DISTINCT FROM CASE
                  WHEN cr.last_increment_date IS NULL THEN mr.last_increment_date
                  WHEN mr.last_increment_date IS NULL THEN cr.last_increment_date
                  ELSE greatest(cr.last_increment_date, mr.last_increment_date)
              END
          )
    ) AS counters_to_update,
    count(*) FILTER (
        WHERE cr.chore_id IS NOT NULL AND cr.active IS DISTINCT FROM mr.active
    ) AS active_flags_that_differ
FROM mapped_responsibilities mr
LEFT JOIN chore_responsibilities cr
  ON cr.chore_id = mr.choredebt_chore_id
 AND cr.person_id = mr.target_person_id
WHERE mr.choredebt_chore_id IS NOT NULL;

\echo
\echo 'Active flags that differ (left unchanged unless --sync-active):'
SELECT
    cm.code,
    p.name AS person,
    cr.active AS choredebt_active,
    mr.active AS sqlite_active
FROM mapped_responsibilities mr
JOIN chore_map cm ON cm.legacy_chore_id = mr.legacy_chore_id
JOIN persons p ON p.id = mr.target_person_id
JOIN chore_responsibilities cr
  ON cr.chore_id = mr.choredebt_chore_id
 AND cr.person_id = mr.target_person_id
WHERE mr.choredebt_chore_id IS NOT NULL
  AND cr.active IS DISTINCT FROM mr.active
ORDER BY cm.code, p.name;

\echo
\echo 'Event plan:'
SELECT
    (SELECT count(*) FROM mapped_events WHERE choredebt_chore_id IS NOT NULL) AS sqlite_events_on_mapped_chores,
    (SELECT count(*) FROM events_already_present) AS already_present,
    (SELECT count(*) FROM events_completing_open) AS open_events_to_complete,
    (SELECT count(*) FROM events_to_insert) AS events_to_insert,
    (SELECT count(*) FROM open_events_skipped) AS sqlite_open_skipped,
    (
        SELECT count(*)
        FROM mapped_events
        WHERE choredebt_chore_id IS NULL
    ) AS events_waiting_on_new_chores;

\echo
\echo 'Open events that will be completed from SQLite:'
SELECT
    eco.code,
    eco.choredebt_event_id,
    p.name AS person,
    eco.completed_at
FROM events_completing_open eco
JOIN persons p ON p.id = eco.target_person_id
ORDER BY eco.code, eco.choredebt_event_id;

\echo
\echo 'SQLite open events skipped because ChoreDebt already has an open event:'
SELECT * FROM open_events_skipped ORDER BY code, legacy_event_id;

\echo
\echo 'Actualize plan:'
SELECT
    (SELECT count(*) FROM chore_map WHERE choredebt_chore_id IS NULL) AS chores_to_insert,
    (SELECT count(*) FROM chore_map WHERE choredebt_chore_id IS NOT NULL) AS chores_reused,
    (
        SELECT count(*)
        FROM mapped_responsibilities mr
        WHERE mr.choredebt_chore_id IS NOT NULL
          AND NOT EXISTS (
              SELECT 1
              FROM chore_responsibilities cr
              WHERE cr.chore_id = mr.choredebt_chore_id
                AND cr.person_id = mr.target_person_id
          )
    ) AS responsibilities_to_insert,
    (SELECT count(*) FROM events_completing_open) AS open_events_to_complete,
    (SELECT count(*) FROM events_to_insert) AS events_to_insert,
    (
        SELECT count(*)
        FROM mapped_events
        WHERE choredebt_chore_id IS NULL
    ) AS events_on_chores_to_insert;

\if :apply

INSERT INTO chore_responsibilities (
    chore_id,
    person_id,
    active,
    days_missed,
    last_increment_date
)
SELECT
    mr.choredebt_chore_id,
    mr.target_person_id,
    mr.active,
    mr.days_missed,
    mr.last_increment_date
FROM mapped_responsibilities mr
WHERE mr.choredebt_chore_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM chore_responsibilities cr
      WHERE cr.chore_id = mr.choredebt_chore_id
        AND cr.person_id = mr.target_person_id
  );

UPDATE chore_responsibilities cr
SET
    days_missed = greatest(cr.days_missed, mr.days_missed),
    last_increment_date = CASE
        WHEN cr.last_increment_date IS NULL THEN mr.last_increment_date
        WHEN mr.last_increment_date IS NULL THEN cr.last_increment_date
        ELSE greatest(cr.last_increment_date, mr.last_increment_date)
    END
FROM mapped_responsibilities mr
WHERE cr.chore_id = mr.choredebt_chore_id
  AND cr.person_id = mr.target_person_id;

\if :sync_active
UPDATE chore_responsibilities cr
SET active = mr.active
FROM mapped_responsibilities mr
WHERE cr.chore_id = mr.choredebt_chore_id
  AND cr.person_id = mr.target_person_id;
\endif

UPDATE chore_events ce
SET
    completed_at = eco.completed_at,
    completed_by = eco.completed_by,
    late_seconds = eco.late_seconds
FROM events_completing_open eco
WHERE ce.id = eco.choredebt_event_id
  AND ce.completed_at IS NULL;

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
    ei.choredebt_chore_id,
    :'target_group_id'::INTEGER,
    ei.target_person_id,
    ei.assigned_at,
    NULL,
    ei.completed_at,
    ei.completed_by,
    ei.late_seconds
FROM events_to_insert ei
ORDER BY ei.legacy_event_id;

\echo
\echo 'Applied catch-up:'
SELECT
    (SELECT count(*) FROM chore_map) AS mapped_chores,
    (
        SELECT count(*)
        FROM mapped_responsibilities mr
        JOIN chore_responsibilities cr
          ON cr.chore_id = mr.choredebt_chore_id
         AND cr.person_id = mr.target_person_id
    ) AS mapped_responsibilities,
    (SELECT count(*) FROM events_completing_open) AS open_events_completed,
    (SELECT count(*) FROM events_to_insert) AS events_inserted;

COMMIT;
\echo 'Actualize committed'

\else

ROLLBACK;
\echo
\echo 'Dry run complete: no persistent ChoreDebt rows or sequences were changed'
\echo 'Run again with --apply after reviewing the mapping and actualize plan'

\endif
