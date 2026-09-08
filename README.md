# ChoreDebt

Kotlin / Spring Boot service for group debts and household chores. Hexagonal modules:

- `domain` — models and ports
- `usecase` — application services
- `adapters/inbound-rest` — JSON auth API and DivKit / SSE
- `adapters/inbound-web` — authenticated browser UI (`/` entry point)
- `adapters/inbound-tg` — Telegram bot and chore reminder scheduler
- `adapters/outbound-db` — PostgreSQL / JPA / Flyway
- `test-support` — shared Testcontainers PostgreSQL base for integration tests
- `bootstrap` — Spring Boot application

## Run

```bash
./gradlew test             # unit + integration tests (profile `test`, Testcontainers PostgreSQL; Docker required)
./gradlew local            # Docker Compose Postgres + bootRun with profile `local`
./gradlew :bootstrap:bootJar
./gradlew dockerBuild       # build and load one local Docker image
./gradlew deploy           # verify, build, and push the Docker Hub image
```

| Profile | Purpose                                                                                                                                                      |
|---------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `local` | Run the app on your machine. App/DB: `.env.local` (from `env.local.example`). Docker engine: `.env` (`DOCKER_HOST`, optional `DOCKER`; from `.env.example`). |
| `test`  | Gradle `test` / IDE tests only. Datasource comes from Testcontainers, not `.env.local`.                                                                      |
| `prod`  | Container deployment. Configuration comes from environment variables loaded by Compose.                                                                     |

Do not copy secrets from `chore-bot`. Leave `BOT_TOKEN` unset in `.env.local` unless you want Telegram polling on this
machine.

## Docker image and deployment

The default repository is `watisluv/choredebt`; override it with
`CHOREDEBT_IMAGE` in `.env` or the process environment. `./gradlew dockerBuild`
builds the Boot JAR and loads the `DOCKER_PLATFORM` image into the local Docker
daemon. `./gradlew deploy` runs every subproject check and publishes a
multi-platform image for `DOCKER_PLATFORMS`, tagged with both
`CHOREDEBT_IMAGE_TAG` and the Gradle project version.

Authenticate once with `docker login`, or provide `DOCKER_USERNAME` and
`DOCKER_PASSWORD` as process environment variables in CI. The password is sent
to Docker through standard input and must not be stored in `.env`.

For the first server deployment:

```bash
cp .env.example .env
# Set strong, non-empty DB_PASSWORD and AUTH_JWT_SECRET values in .env.
# Set BOT_TOKEN only when this instance should own Telegram polling.
docker compose up -d
```

Compose loads application defaults from `.env.example`, then overrides them
from the gitignored `.env`. It pulls the configured ChoreDebt image, waits for
PostgreSQL to become healthy, starts the service with the `prod` profile, and
Flyway applies pending migrations. Subsequent `docker compose up -d` calls pull
the selected tag again because the application service uses `pull_policy:
always`.

PostgreSQL is published on loopback only; the application listens on `APP_PORT`. 
Keep `WEB_SECURE_COOKIES=true` behind HTTPS,
or explicitly disable it only for a temporary direct-HTTP deployment.

## Browser entry

| Path                   | Purpose                                                 |
|------------------------|---------------------------------------------------------|
| `/`                    | Login / register / restore, or redirect into the app    |
| `/app/debts`           | Balances, split / each                                  |
| `/app/history`         | Paginated history, cancel last own transaction          |
| `/app/chores`          | Open chores, take, complete, eligibility                |
| `/app/leaderboard`     | Per-chore completion leaders                            |
| `/app/chores/settings` | Fresh chore catalog setup                               |
| `/app/profile`         | Group code, Telegram link, timezone / reminder settings |

Existing `/auth/**` and `/div/**` contracts stay for the DivKit client.

## Chores UI test data

With the local PostgreSQL container running, seed three open chores in `NORMAL`,
`WARNING`, and `OVERDUE` states for the group of an existing person:

```bash
bash scripts/chores/seed-ui-test-data.sh <signed-in-person-id>
```

The script is repeatable: it replaces only chores whose codes start with the
dedicated `ui_test_` names. It also creates responsibility rows for group
members so the participation display can be checked. Remove those rows with:

```bash
bash scripts/chores/clear-ui-test-data.sh <signed-in-person-id>
```

## Import from chore-bot

Import the legacy chore-bot SQLite catalog, responsibilities, and event history
into an existing ChoreDebt group. The default run is read-only:

```bash
bash scripts/migration/import-chore-bot.sh \
  --sqlite /path/to/chores.db \
  --group-id <choredebt-group-id>
```

Review the printed person mapping and row counts, then explicitly apply it:

```bash
bash scripts/migration/import-chore-bot.sh \
  --sqlite /path/to/chores.db \
  --group-id <choredebt-group-id> \
  --apply
```

The import takes a consistent SQLite snapshot and only inserts new `chores`,
`chore_responsibilities`, and `chore_events` rows. It never updates or deletes
existing ChoreDebt rows and never creates people or credentials. Referenced
legacy people must map uniquely to existing members of the target group by
Telegram id, Telegram/account username, or display name. Existing chore-code
conflicts abort the import by default; `--skip-conflicts` explicitly skips the
conflicting chore together with its responsibilities and events.
The legacy weekday/trash/dishes chore IDs are discovered from the source
SQLite triggers instead of being assumed. Nonzero legacy
`Responsible.punishment` accumulators abort because they have no lossless
target; `--discard-punishment` is an explicit acknowledgement after those
values have been handled separately.

For a non-Compose target, set `CHOREDEBT_DATABASE_URL` and ensure `psql` is
installed. Use `--yes` with `--apply` only in non-interactive automation.

## Cutover

1. Deploy the expanded choredebt schema first. Keep the Kotlin bot disabled until Telegram identities and chore catalogs
   exist (`/app/chores/settings` and profile linking). Do not copy `chore-bot` `.env` or `serv.txt`; put JWT, bot, and
   database secrets in environment / profile files.
2. Stop the Go web server, Go Telegram bot, and C++ reminder **before** setting `bot.token` so only one poller and one
   scheduler run.
3. Optionally import the legacy SQLite chore data with the dry-run/apply process above; otherwise configure a fresh
   catalog in `/app/chores/settings`.
4. Leave `/punish` off (`chore.legacy-punish-http: false`). Automatic fines stay off until a group explicitly enables
   them.
5. Keep `chore-bot` as a read-only behavioral reference until parity is signed off, then archive it.

## Merge decisions (chore-bot)

These replace compatibility with known defects in the Go / C++ stack:

- **`old_floors` trigger is not ported.** Activating a person must not immediately deactivate them.
- **Automatic fines are disabled by default.** Overdue reminders must not claim that penalties were applied while
  disabled. When enabled, amounts are **cents** (200.00 → `20000`).
- **`late` is elapsed seconds** between assignment and completion, not a boolean.
- **Trash / dishes / Monday alignment** use stable per-group chore `code` and schedule kind (`continuous` /
  `weekday_aligned`), never hardcoded numeric IDs.
- **Person identity** is JWT for the web, Telegram user id (linked from the profile) for the bot. Username mapping files
  are not required.
- **SQLite people are never imported as accounts.** The optional migration maps them to existing ChoreDebt group
  members.

## DivKit contracts to preserve

- `POST /auth/login|register|restore|refresh`
- `GET /div/auth`, `PATCH /div`, `GET /div/sse`, `GET /div/history`, `POST /div/command`
- SSE event names `snapshot`, `debts.update`, `profile.update`
- Deep links `choredebt://set-tokens`, `drop-tokens`, `notify`, `set-theme`, `nav`
- Header `X-App-Version`; optional `X-Timezone`
