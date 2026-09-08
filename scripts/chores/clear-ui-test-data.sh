#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
person_id="${1:-}"

if [[ ! "$person_id" =~ ^[0-9]+$ ]]; then
  echo "Usage: bash scripts/chores/clear-ui-test-data.sh <signed-in-person-id>" >&2
  exit 2
fi

if [[ ! -f "$root_dir/.env.local" ]]; then
  echo "Missing $root_dir/.env.local; copy env.local.example first." >&2
  exit 2
fi

set -a
[[ -f "$root_dir/.env" ]] && source "$root_dir/.env"
source "$root_dir/.env.local"
set +a

docker_bin="${DOCKER:-docker}"
"$docker_bin" compose \
  -p choredebt-local \
  --env-file "$root_dir/.env.local" \
  -f "$root_dir/docker-compose.yml" \
  exec -T postgres \
  psql -X -v ON_ERROR_STOP=1 -v "person_id=$person_id" -U "$DB_USER" -d "$DB_NAME" \
  < "$root_dir/scripts/chores/clear-ui-test-data.sql"
