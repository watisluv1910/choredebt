#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
sql_file="$root_dir/scripts/migration/migrate-accounts-to-keycloak.sql"

env_file=""
realm="choredebt"
apply=false
assume_yes=false

usage() {
  cat <<'EOF'
Usage:
  bash scripts/migration/migrate-accounts-to-keycloak.sh \
    [--env-file /path/to/.env] [--realm choredebt] [--apply] [--yes]

Creates a Keycloak account for every ChoreDebt person that has none and links
them. Usernames and passwords stay the same: the stored Argon2 hashes are
imported as they are. Usernames become lowercase, as Keycloak requires.

The default is a read-only dry run that lists the people and username
conflicts. Run it with the Docker Compose services postgres and keycloak up,
and the web app already upgraded once so that Flyway has added the new column.

Options:
  --env-file PATH  Compose environment file (default: .env, with .env.local as
                   a development fallback)
  --realm NAME     Keycloak realm (default: choredebt)
  --apply          Create and link the accounts
  --yes            Skip the interactive confirmation required by --apply
  -h, --help       Show this help

CHOREDEBT_COMPOSE_PROJECT may override the Compose project name. The script
signs in to Keycloak with the bootstrap administrator from the container
environment; set KEYCLOAK_ADMIN and KEYCLOAK_ADMIN_PASSWORD to use another one.
EOF
}

while (($# > 0)); do
  case "$1" in
    --env-file)
      [[ $# -ge 2 ]] || { echo "--env-file requires a path" >&2; exit 2; }
      env_file="$2"
      shift 2
      ;;
    --realm)
      [[ $# -ge 2 ]] || { echo "--realm requires a name" >&2; exit 2; }
      realm="$2"
      shift 2
      ;;
    --apply)
      apply=true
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

if [[ -z "$env_file" ]]; then
  if [[ -f "$root_dir/.env" ]]; then
    env_file="$root_dir/.env"
  else
    env_file="$root_dir/.env.local"
  fi
fi
[[ -f "$env_file" ]] || { echo "Env file not found: $env_file" >&2; exit 2; }
[[ "$realm" =~ ^[A-Za-z0-9_-]+$ ]] || { echo "Invalid realm name: $realm" >&2; exit 2; }

compose_command=("${DOCKER:-docker}" compose)
if [[ -n "${CHOREDEBT_COMPOSE_PROJECT:-}" ]]; then
  compose_command+=(-p "$CHOREDEBT_COMPOSE_PROJECT")
fi
compose_command+=(--env-file "$env_file" -f "$root_dir/docker-compose.yml")

for service in postgres keycloak; do
  health="$("${compose_command[@]}" ps --format '{{.Health}}' "$service")"
  if [[ "$health" != "healthy" ]]; then
    echo "The Docker Compose $service service is not ready (status: ${health:-not running})." >&2
    echo "Start it with: docker compose up -d --wait" >&2
    exit 2
  fi
done

run_sql() {
  "${compose_command[@]}" exec -T postgres \
    sh -c 'exec psql -X -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" --pset=pager=off "$@"' sh \
    -v report=false -v export=false -v link=false "$@" < "$sql_file"
}

# The password stays inside the container environment and never reaches the host's process list.
run_kcadm() {
  "${compose_command[@]}" exec -T \
    -e KEYCLOAK_ADMIN -e KEYCLOAK_ADMIN_PASSWORD keycloak \
    sh -c '
      set -e
      config=$(mktemp)
      trap "rm -f $config" EXIT
      /opt/keycloak/bin/kcadm.sh config credentials --config "$config" \
        --server http://localhost:8080 --realm master \
        --user "${KEYCLOAK_ADMIN:-$KC_BOOTSTRAP_ADMIN_USERNAME}" \
        --password "${KEYCLOAK_ADMIN_PASSWORD:-$KC_BOOTSTRAP_ADMIN_PASSWORD}" >&2
      /opt/keycloak/bin/kcadm.sh "$@" --config "$config"
    ' sh "$@"
}

run_sql -v report=true

if [[ "$apply" != true ]]; then
  echo "Mode: DRY RUN (nothing was changed). Resolve conflicts, then add --apply."
  exit 0
fi

if [[ "$assume_yes" != true ]]; then
  [[ -t 0 ]] || {
    echo "--apply requires an interactive terminal or the explicit --yes option" >&2
    exit 2
  }
  printf 'Type "MIGRATE" to create these accounts in realm %s: ' "$realm"
  read -r confirmation
  [[ "$confirmation" == "MIGRATE" ]] || {
    echo "Confirmation did not match; nothing was changed" >&2
    exit 2
  }
fi

result="$(run_sql -v export=true | run_kcadm create partialImport -r "$realm" -o -f -)"
run_sql -v link=true -v "result=$result"
