#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
sql_file="$root_dir/scripts/migration/import-chore-bot.sql"

source_db=""
target_group_id=""
env_file="$root_dir/.env.local"
apply=false
assume_yes=false
skip_conflicts=false
discard_punishment=false

usage() {
  cat <<'EOF'
Usage:
  bash scripts/migration/import-chore-bot.sh \
    --sqlite /path/to/chores.db \
    --group-id CHOREDEBT_GROUP_ID \
    [--env-file /path/to/.env.local] \
    [--skip-conflicts] [--discard-punishment] [--apply] [--yes]

The default is a read-only dry run. It validates the SQLite database, prints
the person mapping and planned row counts, and makes no persistent PostgreSQL
changes.

Target connection:
  - Set CHOREDEBT_DATABASE_URL to use a locally installed psql directly; or
  - Leave it unset to use the project's Docker Compose PostgreSQL service and
    DB_USER/DB_NAME from --env-file.
  - CHOREDEBT_DB_NAME and CHOREDEBT_COMPOSE_PROJECT may override the Compose
    database and project names without changing the env file.

Options:
  --sqlite PATH       Legacy chore-bot SQLite database
  --group-id ID       Existing ChoreDebt group receiving imported chores
  --env-file PATH     Compose environment file (default: .env.local)
  --skip-conflicts    Skip legacy chores whose generated code already exists;
                      their responsibilities and events are skipped as well
  --discard-punishment
                      Explicitly acknowledge that nonzero legacy punishment
                      accumulator values have no safe ChoreDebt target
  --apply             Commit the additive import
  --yes               Skip the interactive confirmation required by --apply
  -h, --help          Show this help
EOF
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
    --skip-conflicts)
      skip_conflicts=true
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
[[ -f "$sql_file" ]] || { echo "Migration SQL not found: $sql_file" >&2; exit 2; }
command -v sqlite3 >/dev/null ||
  { echo "sqlite3 is required but was not found in PATH" >&2; exit 2; }

if [[ "$apply" == true && "$assume_yes" != true ]]; then
  if [[ ! -t 0 ]]; then
    echo "--apply requires an interactive terminal or the explicit --yes option" >&2
    exit 2
  fi
  printf 'Type "APPLY %s" to import into ChoreDebt group %s: ' \
    "$target_group_id" "$target_group_id"
  read -r confirmation
  [[ "$confirmation" == "APPLY $target_group_id" ]] || {
    echo "Confirmation did not match; nothing was changed" >&2
    exit 2
  }
fi

tmp_dir="$(mktemp -d "${TMPDIR:-/tmp}/chore-bot-import.XXXXXXXX")"
chmod 700 "$tmp_dir"
trap 'rm -rf "$tmp_dir"' EXIT

snapshot="$tmp_dir/legacy.sqlite"
sqlite3 -readonly -batch "$source_db" ".backup $snapshot"

if [[ "$(sqlite3 -readonly -batch "$snapshot" 'PRAGMA quick_check;')" != "ok" ]]; then
  echo "SQLite quick_check failed; refusing to import" >&2
  exit 1
fi

foreign_key_problems="$(sqlite3 -readonly -batch "$snapshot" 'PRAGMA foreign_key_check;')"
if [[ -n "$foreign_key_problems" ]]; then
  echo "SQLite foreign_key_check found invalid references; refusing to import" >&2
  printf '%s\n' "$foreign_key_problems" >&2
  exit 1
fi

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
  echo "Legacy trash and dishes triggers point to the same chore; refusing to import" >&2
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
  "SELECT chore_id, person_id, active, days_missed, hex(increment_date), punishment
   FROM Responsible ORDER BY chore_id, person_id;"
sqlite_export "$tmp_dir/events.tsv" \
  "SELECT id, chore_id, person_id, date, late FROM Events ORDER BY id;"

if [[ -f "$env_file" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$env_file"
  [[ -f "$root_dir/.env" ]] && source "$root_dir/.env"
  set +a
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
  compose_project="${CHOREDEBT_COMPOSE_PROJECT:-choredebt-local}"
  docker_bin="${DOCKER:-docker}"
  command -v "$docker_bin" >/dev/null ||
    { echo "Docker CLI not found: $docker_bin" >&2; exit 2; }
  psql_command=(
    "$docker_bin" compose
    -p "$compose_project"
    --env-file "$env_file"
    -f "$root_dir/docker-compose.yml"
    exec -T postgres
    psql -X -U "$DB_USER" -d "$target_db_name"
  )
  target_description="Docker Compose database $target_db_name"
fi

echo "Legacy source: $source_db"
echo "Target: $target_description, group $target_group_id"
echo "Detected special chore ids: weekday=$weekday_chore_id, trash=$trash_chore_id, dishes=$dishes_chore_id"
if [[ "$apply" == true ]]; then
  echo "Mode: APPLY (persistent INSERTs enabled)"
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
SELECT pg_advisory_xact_lock(112881210, :'target_group_id'::INTEGER);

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
  -v "skip_conflicts=$skip_conflicts" \
  -v "discard_punishment=$discard_punishment" \
  -v "weekday_chore_id=$weekday_chore_id" \
  -v "trash_chore_id=$trash_chore_id" \
  -v "dishes_chore_id=$dishes_chore_id" \
  --set=VERBOSITY=verbose \
  --pset=pager=off
