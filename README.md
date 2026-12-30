# ChoreDebt

Kotlin / Spring Boot service for group debts and household chores. Hexagonal
modules and a two-process deploy (web + worker) are described in
[ARCHITECTURE.md](ARCHITECTURE.md). Known weak spots and what to do about them
are in [ARCHITECTURE-PROPOSALS.md](ARCHITECTURE-PROPOSALS.md).

Hexagonal modules:

- `domain` — models and ports
- `usecase` — application services
- `adapters/inbound-rest` — JSON auth API and DivKit / SSE
- `adapters/inbound-web` — authenticated browser UI (`/` entry point), installable as an app
- `adapters/inbound-tg` — Telegram bot and chore reminder scheduler
- `adapters/outbound-db` — PostgreSQL / JPA / Flyway
- `adapters/outbound-keycloak` — login, registration, and sessions through Keycloak
- `adapters/outbound-push` — notifications on phones and in browsers (Web Push)
- `test-support` — shared Testcontainers PostgreSQL base for integration tests
- `web` — HTTP application (DivKit, Thymeleaf, SSE, Postgres LISTEN)
- `worker` — Telegram long-poller and daily chore job

## Run

```bash
./gradlew test             # unit + integration tests (profile `test`, Testcontainers PostgreSQL; Docker required)
./gradlew local            # Docker Compose Postgres and Keycloak + one web process + one worker process
./gradlew :web:bootRunLocal
./gradlew :worker:bootRunLocal
./gradlew :web:bootJar :worker:bootJar
./gradlew dockerBuild      # build and load web + worker images
./gradlew deploy          # verify, build, and push both Docker Hub images
```

| Profile | Purpose                                                                                                                                                      |
|---------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `local` | Run the app on your machine. App/DB: `.env.local` (from `env.local.example`). Docker engine: `.env` (`DOCKER_HOST`, optional `DOCKER`; from `.env.example`). |
| `test`  | Gradle `test` / IDE tests only. Datasource comes from Testcontainers, not `.env.local`.                                                                      |
| `prod`  | Container deployment. Configuration comes from environment variables loaded by Compose.                                                                     |

Do not copy secrets from `chore-bot`. Leave `BOT_TOKEN` unset in `.env.local` unless you want Telegram polling on this
machine. The local Keycloak console is at <http://localhost:8180> (`admin` / `admin`).

## Docker image and deployment

The default repositories are `watisluv/choredebt` (web) and
`watisluv/choredebt-worker`; override them with `CHOREDEBT_IMAGE` /
`CHOREDEBT_WORKER_IMAGE` in `.env` or the process environment. `./gradlew dockerBuild`
builds both Boot JARs and loads the `DOCKER_PLATFORM` images into the local Docker
daemon. `./gradlew deploy` runs every subproject check and publishes
multi-platform images for `DOCKER_PLATFORMS`, tagged with both
`CHOREDEBT_IMAGE_TAG` and the Gradle project version.

Authenticate once with `docker login`, or provide `DOCKER_USERNAME` and
`DOCKER_PASSWORD` as process environment variables in CI. The password is sent
to Docker through standard input and must not be stored in `.env`.

For the first server deployment:

```bash
cp .env.example .env
# Set DB_PASSWORD, KEYCLOAK_DB_PASSWORD, KEYCLOAK_ADMIN_PASSWORD, and KEYCLOAK_CLIENT_SECRET.
# Set APP_PUBLIC_URL and KEYCLOAK_PUBLIC_URL to the addresses people open.
bash scripts/push/generate-keys.sh   # paste both lines into .env
# Set BOT_TOKEN if you use the bot; Compose passes it only to choredebt-worker.
docker compose up -d
```

Compose loads application defaults from `.env.example`, then overrides them
from the gitignored `.env`. It pulls the web and worker images, waits for
PostgreSQL to become healthy, starts Keycloak with its own database, then
**one web** and **one worker** with the `prod` profile, and Flyway applies
pending migrations (both processes may migrate; Postgres serializes that).
Subsequent `docker compose up -d` calls pull the selected tags again because
the application services use `pull_policy: always`.

Scale web with more `choredebt-web` replicas; keep a **single** worker.
Do not buffer `/app/events` or `/div/sse` on a load balancer.

PostgreSQL and Keycloak are published on loopback only; the application listens on `APP_PORT`.
Keep `WEB_SECURE_COOKIES=true` behind HTTPS,
or explicitly disable it only for a temporary direct-HTTP deployment.

## Login

Accounts and passwords live in Keycloak. The browser signs in on Keycloak's own
pages (authorization code flow with PKCE), so the application never sees the
password. Only the DivKit client still sends it through `/auth/login`. The realm
`choredebt` is imported from `keycloak/choredebt-realm.json` on the first start
only; change it later in the Keycloak console.

Give Keycloak its own host name behind the reverse proxy, for example
`https://auth.example.com` → `127.0.0.1:8180`, and pass the `X-Forwarded-*`
headers. `KEYCLOAK_PUBLIC_URL` must be exactly this address: tokens issued for
another one are rejected.

Password-reset letters need an SMTP server: *Realm settings → Email* in the
console. People add their address on the page behind «Пароль и почта» in the
profile. Leave *Revoke refresh token* off: several browser tabs may use the same
token at once.

People join a group by the invitation link from the profile page. It works for a
week, for everybody who has it, until somebody replaces it. Only a person who is
alone in their group can move to another one.

### Upgrade from a version with its own passwords

1. Add the new variables from `.env.example` to `.env` and remove `AUTH_*`.
2. Start the new version while it is not yet open to people, so Flyway adds the
   columns and Keycloak imports the realm: `docker compose up -d --wait`.
3. Look at the accounts and conflicts, then create them in Keycloak:

   ```bash
   bash scripts/migration/migrate-accounts-to-keycloak.sh
   bash scripts/migration/migrate-accounts-to-keycloak.sh --apply
   ```

Usernames and passwords stay the same; the stored Argon2 hashes are imported as
they are. Everybody has to sign in once again. The script may be repeated, it
skips people who are already linked.

## Installed app and notifications

The site can be installed from the browser menu or with the button on the profile
page. Notifications are turned on there too, for each device separately. They come
when somebody records or cancels a debt with you, gives you a chore, takes or
finishes yours, or joins the group, and once a day with your open chores and fines.

- HTTPS is required (`http://localhost` works for development).
- On iPhone and iPad (16.4 or newer) notifications appear only after the app is
  added to the Home Screen.
- Web and worker need the same `PUSH_PUBLIC_KEY` and `PUSH_PRIVATE_KEY`. Without
  them the switch is hidden. After the keys change, devices receive nothing until
  their owners open the app.
- The server sends messages to the push services of Chrome, Edge, Firefox, and
  Safari; allow outgoing HTTPS to them. For another service set `PUSH_ALLOWEDHOSTS`
  to the complete comma-separated list (defaults are in `PushProperties`).

## Browser entry

| Path                   | Purpose                                                 |
|------------------------|---------------------------------------------------------|
| `/`                    | Login page, or redirect into the app                    |
| `/login`, `/register`  | Keycloak's login and registration forms                 |
| `/invite/{token}`      | Invitation to a group                                   |
| `/app/debts`           | Balances, split / each                                  |
| `/app/history`         | Paginated history, cancel last own transaction          |
| `/app/personal`        | Own income and expenses, visible only to their owner    |
| `/app/chores`          | Open chores, take, complete, eligibility                |
| `/app/leaderboard`     | Per-chore completion leaders                            |
| `/app/chores/settings` | Fresh chore catalog setup                               |
| `/app/profile`         | Name, invitation, Telegram, app, timezone / reminders   |

`/auth/**` and `/div/**` stay for the DivKit client, see
[DivKit contracts](#divkit-contracts-to-preserve).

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
into an existing ChoreDebt group. On a production Compose server the script
automatically uses the root `.env` and the Compose project declared in
`docker-compose.yml`; neither `psql` nor `--env-file` is required on the host.
Install the `sqlite3` command and start ChoreDebt first:

```bash
docker compose up -d --wait
docker compose exec postgres sh -c \
  'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select group_id, count(*) as people from persons group by group_id order by group_id;"'
```

Every legacy person referenced by a responsibility or event must already have
a matching account in the target ChoreDebt group. Keep `BOT_TOKEN` disabled in
ChoreDebt while the legacy bot owns Telegram polling.

The default import run is read-only and may be performed while chore-bot is
still running because the script takes a consistent SQLite snapshot:

```bash
bash scripts/migration/import-chore-bot.sh \
  --sqlite /path/to/chore-bot/chores.db \
  --group-id <choredebt-group-id>
```

Review the person mapping, chore mapping, and row counts. Before the final
import, stop every legacy process that can write to `chores.db`, rerun the dry
run, and then apply while those legacy processes remain stopped. Stopping the
ChoreDebt application during this short window also prevents its scheduler or
users from changing the target data:

```bash
docker compose stop choredebt-web choredebt-worker

bash scripts/migration/import-chore-bot.sh \
  --sqlite /path/to/chore-bot/chores.db \
  --group-id <choredebt-group-id>

bash scripts/migration/import-chore-bot.sh \
  --sqlite /path/to/chore-bot/chores.db \
  --group-id <choredebt-group-id> \
  --apply

docker compose up -d --wait choredebt-web choredebt-worker
```

The interactive run requires typing `APPLY <choredebt-group-id>`. Use
`--discard-punishment` only after separately accounting for the reported
legacy punishment accumulators. Use `--skip-conflicts` only after verifying
that skipping an existing chore and all its responsibilities/events is
intentional.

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

People who are inactive in chore-bot get no chores until somebody ticks them in
`/app/chores/settings`. This also holds for people imported by earlier versions.

For a non-Compose target, set `CHOREDEBT_DATABASE_URL` and ensure `psql` is
installed. Pass `--env-file .env.local` and
`CHOREDEBT_COMPOSE_PROJECT=choredebt-local` for the Gradle-managed local
database. Use `--yes` with `--apply` only in non-interactive automation.

## Actualize from chore-bot

After ChoreDebt already has the imported catalog, use
`scripts/migration/actualize-chore-bot.sh` to catch up from a later
`chores.db`. Matching chores are reused by code (`trash`, `dishes`,
`legacy_<id>`). The script inserts missing chores, missing
responsibilities, and SQLite events that are not already present; it can
complete a ChoreDebt open event from a SQLite completion for the same
person when the assignment timestamps are within three days. Existing
`active` flags are left unchanged unless you pass `--sync-active`.
`days_missed` / `last_increment_date` take the greater of the two values.

Orphaned SQLite `Responsible` / `Events` rows that point at a deleted
chore (the `foreign_key_check` failure `Responsible|…|Chore|…`) are
dropped from the snapshot only; `chores.db` is not modified.

```bash
docker compose stop choredebt-web choredebt-worker

bash scripts/migration/actualize-chore-bot.sh \
  --sqlite /path/to/chore-bot/chores.db \
  --group-id <choredebt-group-id>

bash scripts/migration/actualize-chore-bot.sh \
  --sqlite /path/to/chore-bot/chores.db \
  --group-id <choredebt-group-id> \
  --apply

docker compose up -d --wait choredebt-web choredebt-worker
```

The interactive run requires typing `ACTUALIZE <choredebt-group-id>`.
Do not use `import-chore-bot.sh --skip-conflicts` for this catch-up; that
skips the overlapping chore and all of its new events.

## Cutover

1. Deploy the expanded choredebt schema first. Keep the Kotlin bot disabled until Telegram identities and chore catalogs
   exist (`/app/chores/settings` and profile linking). Do not copy `chore-bot` `.env` or `serv.txt`; put Keycloak, bot,
   and database secrets in environment / profile files.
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
- **Person identity** is the Keycloak account for the web, Telegram user id (linked from the profile) for the bot.
  Username mapping files are not required.
- **SQLite people are never imported as accounts.** The optional migration maps them to existing ChoreDebt group
  members.

## DivKit contracts to preserve

- `POST /auth/login|register|refresh`: username and password (no group code) in, access and refresh tokens out; `503`
  means Keycloak does not answer and the same tokens stay valid
- `POST /auth/restore`: only `username`; always `202`, and Keycloak mails a reset link
- `GET /div/auth`, `PATCH /div`, `GET /div/sse`, `GET /div/history`, `POST /div/command`
- SSE event names `snapshot`, `debts.update`, `profile.update`
- Deep links `choredebt://set-tokens`, `drop-tokens`, `notify`, `set-theme`, `nav`
- Header `X-App-Version`; optional `X-Timezone`
