#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
sql_file="$root_dir/scripts/migration/actualize-chore-bot.sql"

source_db=""
target_group_id=""
env_file=""
apply=false
assume_yes=false
sync_active=false
discard_punishment=false

usage() {
  cat <<'EOF'
Usage:
  bash scripts/migration/actualize-chore-bot.sh \
    --sqlite /path/to/chores.db \
    --group-id CHOREDEBT_GROUP_ID \
    [--env-file /path/to/.env] \
    [--sync-active] [--discard-punishment] [--apply] [--yes]

Catch up an existing ChoreDebt group from a later chore-bot SQLite dump.
Unlike import-chore-bot.sh, matching chore codes (trash, dishes, legacy_<id>)
are reused: new completed events are inserted, matching open events can be
closed, and missing chores/responsibilities are added. Existing ChoreDebt
rows are never deleted. People and credentials are never created.

The default is a read-only dry run.

Orphaned SQLite Responsible/Events rows (FK to a missing Chore or Person)
are dropped from the snapshot only; the source chores.db is not modified.

Target connection:
  - Set CHOREDEBT_DATABASE_URL to use a locally installed psql directly; or
  - Leave it unset to use the running Docker Compose PostgreSQL service and
    DB_USER/DB_NAME from --env-file.
  - CHOREDEBT_DB_NAME and CHOREDEBT_COMPOSE_PROJECT may override the Compose
    database and project names without changing the env file.

Options:
  --sqlite PATH       Legacy chore-bot SQLite database
  --group-id ID       Existing ChoreDebt group to actualize
  --env-file PATH     Compose environment file (default: .env, with
                      .env.local as a development fallback)
  --sync-active       Also copy Responsible.active onto existing
                      chore_responsibilities rows (off by default so a
                      ChoreDebt /inactive is not overwritten)
  --discard-punishment
                      Explicitly acknowledge that nonzero legacy punishment
                      accumulator values have no safe ChoreDebt target
  --apply             Commit the catch-up
  --yes               Skip the interactive confirmation required by --apply
  -h, --help          Show this help
EOF
}

dotenv_value() {
  local file="$1"
  local wanted_key="$2"
  local line key value

  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    line="${line#"${line%%[![:space:]]*}"}"
    [[ -n "$line" && "${line:0:1}" != "#" && "$line" == *"="* ]] || continue
    if [[ "$line" == export\ * ]]; then
      line="${line#export }"
    fi

    key="${line%%=*}"
    key="${key%"${key##*[![:space:]]}"}"
    [[ "$key" == "$wanted_key" ]] || continue

    value="${line#*=}"
    value="${value#"${value%%[![:space:]]*}"}"
    value="${value%"${value##*[![:space:]]}"}"
    if (( ${#value} >= 2 )) &&
      { [[ "${value:0:1}" == '"' && "${value: -1}" == '"' ]] ||
        [[ "${value:0:1}" == "'" && "${value: -1}" == "'" ]]; }; then
      value="${value:1:${#value}-2}"
    fi
    printf '%s' "$value"
    return 0
  done < "$file"

  return 1
}

load_connection_setting() {
  local key="$1"
  local value
  printenv "$key" >/dev/null 2>&1 && return

  if value="$(dotenv_value "$env_file" "$key")"; then
    :
  elif [[ "$env_file" != "$root_dir/.env" && -f "$root_dir/.env" ]] &&
    value="$(dotenv_value "$root_dir/.env" "$key")"; then
    :
  else
    return 0
  fi

  if [[ "$key" == "DOCKER" || "$key" == "DOCKER_HOST" || "$key" == "DOCKER_CONFIG" ]]; then
    value="${value//\$\{HOME\}/$HOME}"
    value="${value//\$HOME/$HOME}"
    if [[ "$value" == "~" || "$value" == "~/"* ]]; then
      value="$HOME${value:1}"
    fi
  fi

  printf -v "$key" '%s' "$value"
  export "$key"
}

repair_snapshot_orphans() {
  local db="$1"
  local fk
  local responsible_orphans
  local event_orphans

  fk="$(sqlite3 -batch "$db" 'PRAGMA foreign_key_check;')"
  [[ -n "$fk" ]] || return 0

  echo "SQLite foreign_key_check found invalid references."
  echo "Repairing the snapshot only (source file is unchanged):"
  printf '%s\n' "$fk"

  responsible_orphans="$(sqlite3 -batch "$db" \
    "SELECT count(*) FROM Responsible
     WHERE NOT EXISTS (SELECT 1 FROM Chore c WHERE c.id = Responsible.chore_id)
        OR NOT EXISTS (SELECT 1 FROM Person p WHERE p.id = Responsible.person_id);")"
  event_orphans="$(sqlite3 -batch "$db" \
    "SELECT count(*) FROM Events
     WHERE NOT EXISTS (SELECT 1 FROM Chore c WHERE c.id = Events.chore_id)
        OR NOT EXISTS (SELECT 1 FROM Person p WHERE p.id = Events.person_id);")"

  sqlite3 -batch "$db" <<'SQL'
BEGIN;
DELETE FROM Responsible
WHERE NOT EXISTS (SELECT 1 FROM Chore WHERE Chore.id = Responsible.chore_id)
   OR NOT EXISTS (SELECT 1 FROM Person WHERE Person.id = Responsible.person_id);
DELETE FROM Events
WHERE NOT EXISTS (SELECT 1 FROM Chore WHERE Chore.id = Events.chore_id)
   OR NOT EXISTS (SELECT 1 FROM Person WHERE Person.id = Events.person_id);
COMMIT;
SQL

  echo "Dropped snapshot orphans: Responsible=$responsible_orphans Events=$event_orphans"

  fk="$(sqlite3 -batch "$db" 'PRAGMA foreign_key_check;')"
  if [[ -n "$fk" ]]; then
    echo "SQLite foreign_key_check still fails after dropping orphaned Responsible/Events rows:" >&2
    printf '%s\n' "$fk" >&2
    exit 1
  fi
  echo "Snapshot foreign_key_check is clean."
}

while (($# > 0)); do
  case "$1" in
    --sqlite)
      [[ $# -ge 2 ]] || { echo "--sqlite requires a path" >&2; exit 2; }
      source_db="$2"
      shift 2
      ;;
    --group-id)
      [[ $# -ge 2 ]] || { echo "--group-id requires an integer" >&2; exit 2; }
      target_group_id="$2"
      shift 2
      ;;
    --env-file)
      [[ $# -ge 2 ]] || { echo "--env-file requires a path" >&2; exit 2; }
      env_file="$2"
      shift 2
      ;;
    --sync-active)
      sync_active=true
      shift
      ;;
    --apply)
      apply=true
      shift
      ;;
    --discard-punishment)
      discard_punishment=true
      shift
      ;;
    --yes)
      assume_yes=true
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

[[ -n "$source_db" ]] || { echo "Missing required --sqlite" >&2; exit 2; }
[[ -f "$source_db" ]] || { echo "SQLite database not found: $source_db" >&2; exit 2; }
[[ "$target_group_id" =~ ^[1-9][0-9]*$ ]] ||
  { echo "--group-id must be a positive integer" >&2; exit 2; }
[[ -f "$sql_file" ]] || { echo "Actualize SQL not found: $sql_file" >&2; exit 2; }
command -v sqlite3 >/dev/null ||
  { echo "sqlite3 is required but was not found in PATH" >&2; exit 2; }

if [[ -z "$env_file" ]]; then
  if [[ -f "$root_dir/.env" ]]; then
    env_file="$root_dir/.env"
  else
    env_file="$root_dir/.env.local"
  fi
fi

if [[ "$apply" == true && "$assume_yes" != true ]]; then
  if [[ ! -t 0 ]]; then
    echo "--apply requires an interactive terminal or the explicit --yes option" >&2
    exit 2
  fi
  printf 'Type "ACTUALIZE %s" to catch up ChoreDebt group %s: ' \
    "$target_group_id" "$target_group_id"
  read -r confirmation
  [[ "$confirmation" == "ACTUALIZE $target_group_id" ]] || {
    echo "Confirmation did not match; nothing was changed" >&2
    exit 2
  }
fi

tmp_dir="$(mktemp -d "${TMPDIR:-/tmp}/chore-bot-actualize.XXXXXXXX")"
chmod 700 "$tmp_dir"
trap 'rm -rf "$tmp_dir"' EXIT

snapshot="$tmp_dir/legacy.sqlite"
sqlite3 -readonly -batch "$source_db" ".backup $snapshot"

if [[ "$(sqlite3 -readonly -batch "$snapshot" 'PRAGMA quick_check;')" != "ok" ]]; then
  echo "SQLite quick_check failed; refusing to actualize" >&2
  exit 1
fi

repair_snapshot_orphans "$snapshot"

required_columns=(
  "Person:id"
  "Person:name"
  "Person:username"
  "Person:telegram_id"
  "Person:is_male"
  "Chore:id"
  "Chore:name"
  "Chore:period"
  "Chore:miss_price"
  "Chore:punishable"
  "Responsible:chore_id"
  "Responsible:person_id"
  "Responsible:active"
  "Responsible:days_missed"
  "Responsible:increment_date"
  "Responsible:punishment"
  "Events:id"
  "Events:chore_id"
  "Events:person_id"
  "Events:date"
  "Events:late"
)

missing_columns=()
for table_column in "${required_columns[@]}"; do
  table="${table_column%%:*}"
  column="${table_column#*:}"
  present="$(sqlite3 -readonly -batch "$snapshot" \
    "SELECT count(*) FROM pragma_table_info('$table') WHERE lower(name) = lower('$column');")"
  [[ "$present" == "1" ]] || missing_columns+=("$table.$column")
done

if ((${#missing_columns[@]} > 0)); then
  echo "Legacy SQLite schema is missing required columns:" >&2
  printf '  - %s\n' "${missing_columns[@]}" >&2
  exit 1
fi

trigger_chore_id() {
  local trigger_name="$1"
  local trigger_sql
  trigger_sql="$(sqlite3 -readonly -batch "$snapshot" \
    "SELECT sql FROM sqlite_master
     WHERE type = 'trigger' AND lower(name) = lower('$trigger_name')
     LIMIT 1;")"

  if [[ "$trigger_sql" =~ [Nn][Ee][Ww]\.[Cc][Hh][Oo][Rr][Ee]_[Ii][Dd][[:space:]]*=[[:space:]]*([0-9]+) ]]; then
    printf '%s\n' "${BASH_REMATCH[1]}"
  else
    printf '0\n'
  fi
}

weekday_chore_id="$(trigger_chore_id tambur)"
trash_chore_id="$(trigger_chore_id trash)"
dishes_chore_id="$(trigger_chore_id dishes)"

if [[ "$trash_chore_id" != "0" && "$trash_chore_id" == "$dishes_chore_id" ]]; then
  echo "Legacy trash and dishes triggers point to the same chore; refusing to actualize" >&2
  exit 1
fi

sqlite_export() {
  local output_file="$1"
  local query="$2"
  sqlite3 -readonly -batch -tabs -noheader -nullvalue '\N' \
    "$snapshot" "$query" > "$output_file"
  chmod 600 "$output_file"
}

sqlite_export "$tmp_dir/people.tsv" \
  "SELECT id, hex(name), hex(username), telegram_id, is_male FROM Person ORDER BY id;"
sqlite_export "$tmp_dir/chores.tsv" \
  "SELECT id, hex(name), period, miss_price, punishable FROM Chore ORDER BY id;"
sqlite_export "$tmp_dir/responsibilities.tsv" \
  "SELECT chore_id, person_id, active, days_missed,
          CASE
            WHEN increment_date IS NULL OR trim(increment_date) = '' THEN NULL
            ELSE hex(increment_date)
          END,
          punishment
   FROM Responsible ORDER BY chore_id, person_id;"
sqlite_export "$tmp_dir/events.tsv" \
  "SELECT id, chore_id, person_id, date, late FROM Events ORDER BY id;"

if [[ -f "$env_file" ]]; then
  for key in \
    CHOREDEBT_DATABASE_URL \
    CHOREDEBT_DB_NAME \
    CHOREDEBT_COMPOSE_PROJECT \
    DB_USER \
    DB_NAME \
    DOCKER \
    DOCKER_HOST \
    DOCKER_CONFIG; do
    load_connection_setting "$key"
  done
elif [[ -z "${CHOREDEBT_DATABASE_URL:-}" ]]; then
  echo "Target env file not found and CHOREDEBT_DATABASE_URL is unset: $env_file" >&2
  exit 2
fi

if [[ -n "${CHOREDEBT_DATABASE_URL:-}" ]]; then
  command -v psql >/dev/null ||
    { echo "psql is required when CHOREDEBT_DATABASE_URL is set" >&2; exit 2; }
  psql_command=(psql -X "$CHOREDEBT_DATABASE_URL")
  target_description="CHOREDEBT_DATABASE_URL"
else
  : "${DB_USER:?DB_USER is required in $env_file}"
  : "${DB_NAME:?DB_NAME is required in $env_file}"
  target_db_name="${CHOREDEBT_DB_NAME:-$DB_NAME}"
  docker_bin="${DOCKER:-docker}"
  command -v "$docker_bin" >/dev/null ||
    { echo "Docker CLI not found: $docker_bin" >&2; exit 2; }

  compose_command=("$docker_bin" compose)
  if [[ -n "${CHOREDEBT_COMPOSE_PROJECT:-}" ]]; then
    compose_command+=(-p "$CHOREDEBT_COMPOSE_PROJECT")
  fi
  compose_command+=(
    --env-file "$env_file"
    -f "$root_dir/docker-compose.yml"
  )

  postgres_container="$("${compose_command[@]}" ps -q postgres)"
  if [[ -z "$postgres_container" ]]; then
    echo "The Docker Compose postgres service is not running." >&2
    echo "Start it with: docker compose up -d --wait" >&2
    exit 2
  fi

  postgres_health="$(
    "$docker_bin" inspect \
      --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' \
      "$postgres_container"
  )"
  if [[ "$postgres_health" != "healthy" && "$postgres_health" != "running" ]]; then
    echo "The Docker Compose postgres service is not ready (status: $postgres_health)." >&2
    echo "Wait for it with: docker compose up -d --wait" >&2
    exit 2
  fi

  psql_command=(
    "${compose_command[@]}"
    exec -T postgres
    psql -X -U "$DB_USER" -d "$target_db_name"
  )
  target_description="Docker Compose database $target_db_name"
  if [[ -n "${CHOREDEBT_COMPOSE_PROJECT:-}" ]]; then
    target_description+=" (project $CHOREDEBT_COMPOSE_PROJECT)"
  fi
fi

echo "Legacy source: $source_db"
echo "Target: $target_description, group $target_group_id"
echo "Detected special chore ids: weekday=$weekday_chore_id, trash=$trash_chore_id, dishes=$dishes_chore_id"
echo "Sync existing responsibility active flags: $sync_active"
if [[ "$apply" == true ]]; then
  echo "Mode: APPLY (catch-up writes enabled)"
else
  echo "Mode: DRY RUN (no persistent writes)"
fi

{
  cat <<'SQL'
\set ON_ERROR_STOP on
BEGIN ISOLATION LEVEL SERIALIZABLE;
SET LOCAL lock_timeout = '10s';
SET LOCAL statement_timeout = '5min';
SET LOCAL search_path = pg_catalog, public;
SELECT pg_advisory_xact_lock(112881211, :'target_group_id'::INTEGER);

CREATE TEMP TABLE legacy_people_stage (
    id INTEGER,
    name_hex TEXT,
    username_hex TEXT,
    telegram_id BIGINT,
    is_male INTEGER
) ON COMMIT DROP;
COPY legacy_people_stage FROM STDIN;
SQL
  cat "$tmp_dir/people.tsv"
  printf '\\.\n'

  cat <<'SQL'
CREATE TEMP TABLE legacy_chores_stage (
    id INTEGER,
    name_hex TEXT,
    period BIGINT,
    miss_price INTEGER,
    punishable INTEGER
) ON COMMIT DROP;
COPY legacy_chores_stage FROM STDIN;
SQL
  cat "$tmp_dir/chores.tsv"
  printf '\\.\n'

  cat <<'SQL'
CREATE TEMP TABLE legacy_responsibilities_stage (
    chore_id INTEGER,
    person_id INTEGER,
    active INTEGER,
    days_missed INTEGER,
    increment_date_hex TEXT,
    punishment INTEGER
) ON COMMIT DROP;
COPY legacy_responsibilities_stage FROM STDIN;
SQL
  cat "$tmp_dir/responsibilities.tsv"
  printf '\\.\n'

  cat <<'SQL'
CREATE TEMP TABLE legacy_events_stage (
    id INTEGER,
    chore_id INTEGER,
    person_id INTEGER,
    date BIGINT,
    late BIGINT
) ON COMMIT DROP;
COPY legacy_events_stage FROM STDIN;
SQL
  cat "$tmp_dir/events.tsv"
  printf '\\.\n'

  cat "$sql_file"
} | "${psql_command[@]}" \
  -v "target_group_id=$target_group_id" \
  -v "apply=$apply" \
  -v "sync_active=$sync_active" \
  -v "discard_punishment=$discard_punishment" \
  -v "weekday_chore_id=$weekday_chore_id" \
  -v "trash_chore_id=$trash_chore_id" \
  -v "dishes_chore_id=$dishes_chore_id" \
  --set=VERBOSITY=verbose \
  --pset=pager=off
