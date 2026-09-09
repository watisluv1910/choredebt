# Architecture

ChoreDebt is a hexagonal (ports and adapters) Kotlin / Spring Boot system for
group debts and household chores. Two runnable apps share the same domain,
use cases, and PostgreSQL database. The classpath—not Spring profiles—decides
what each process can do.

Related docs: operational runbook in [README.md](README.md), agent notes in
[AGENTS.md](AGENTS.md), DivKit DSL only in [AGENTS-DIVKIT.md](AGENTS-DIVKIT.md).

## Why two processes

HTTP clients (browser and DivKit) need SSE connections and a public port.
Telegram long-polling and the daily chore job must not run twice. Scaling
means **N web replicas and one worker**.

| App    | Gradle module | Classpath                                               | Does                                                                            | Does not                                        |
|--------|---------------|---------------------------------------------------------|---------------------------------------------------------------------------------|-------------------------------------------------|
| Web    | `web`         | `inbound-web`, `inbound-rest`, `outbound-db`, `usecase` | HTTP, cookies, Thymeleaf, DivKit, SSE, Postgres **LISTEN**                      | Telegram polling, daily chore `@Scheduled` job  |
| Worker | `worker`      | `inbound-tg`, `outbound-db`, `usecase`                  | Long-poll bot, `ChoreReminderScheduler`, reminder delivery, Postgres **NOTIFY** | Public HTTP, DivKit/Thymeleaf, SSE hubs, LISTEN |

There are no `web` / `worker` Spring profiles and no `chore.scheduling.enabled`
flags. If a type is not on the classpath, it is not a bean.

Default Compose is `postgres` + `choredebt-web` + `choredebt-worker`. Both apps
run Flyway; Postgres serializes concurrent migrate. The worker has no host
port. `BOT_TOKEN` belongs on the worker only.

```
                    ┌─────────────┐
                    │ Load balancer│  (do not buffer /app/events or /div/sse)
                    └──────┬──────┘
                           │
              ┌────────────┼────────────┐
              ▼            ▼            ▼
           web #1       web #2      (scale web)
              │            │
              └─────┬──────┘        worker (exactly one)
                    │                    │
                    └────────┬───────────┘
                             ▼
                         PostgreSQL
                    (data, Flyway, LISTEN/NOTIFY)
```

## Module map

Dependencies point inward. Adapters depend on `usecase`, never on each other.

```
web ──────────────┐
                  ├── inbound-web ──┐
                  ├── inbound-rest ─┼── usecase ── domain
worker ───────────┤                 │
                  ├── inbound-tg ───┘
                  └── outbound-db ──── usecase ── domain

test-support (Testcontainers PostgreSQL for integration tests)
```

| Module                  | Role                                                                                                            |
|-------------------------|-----------------------------------------------------------------------------------------------------------------|
| `domain`                | Models and ports. No Spring, no JDBC, no HTTP.                                                                  |
| `usecase`               | Application services. Orchestrates ports. Kotlin-logging, JPA annotations only where transactions are required. |
| `adapters/inbound-web`  | Cookie session, Thymeleaf, HTMX, `GET /app/events`.                                                             |
| `adapters/inbound-rest` | `/auth/**`, DivKit `/div/**`, `GET /div/sse`.                                                                   |
| `adapters/inbound-tg`   | Telegram long-poll (`BotBeans` when `bot.token` is set), `ChoreReminderScheduler`, `TelegramReminderDelivery`.  |
| `adapters/outbound-db`  | JPA, Flyway, JWT/auth persistence, NOTIFY publisher, sequences, penalty ledger.                                 |
| `web`                   | `ChoredebtWebApplication`. LISTEN subscriber + SSE dispatch. Scheduling is only the DivKit SSE heartbeat.       |
| `worker`                | `ChoredebtWorkerApplication` with `WebApplicationType.NONE`.                                                    |

`web` and `worker` are thin Boot entrypoints plus process-specific wiring.
Telegram, HTTP, and persistence live in adapter modules so each app is a
classpath composition, not a copy of the business logic.

## Request paths

**Browser.** `/` is login, register, restore, or redirect into `/app/**`.
Session cookies and CSRF. Pages live in `inbound-web`. Live refresh uses
`EventSource("/app/events")`.

**DivKit (native client).** `/div/auth`, `PATCH /div`, `GET /div/sse`,
`GET /div/history`, `POST /div/command`. Cards are built with `divan-dsl` in
`inbound-rest`. SSE event names include `snapshot`, `debts.update`,
`profile.update`.

**JSON auth.** `/auth/login` and related endpoints issue JWT access/refresh
pairs. Both apps load `auth.*` (issuer, HMAC secret, TTLs) because
`outbound-db` auth beans are on both classpaths. The worker does not expose
login HTTP.

**Telegram.** When `bot.token` is set, the worker registers a long-polling bot
on a background thread. Commands go through `CommandParser` / `CommandHandler`
into the same use cases as HTTP. If the token is unset, the daily job still
runs; delivery no-ops.

## Persistence

PostgreSQL is the system of record. Flyway scripts live in
`adapters/outbound-db/src/main/resources/db/migration`. Hibernate
`ddl-auto` is `validate` in local/prod.

Notable concurrency primitives:

- **`debt_operation_id_seq` / `group_id_seq`** (Flyway V7) replace
  `MAX(id)+1` so concurrent web replicas cannot allocate the same
  transaction id or group id.
- **`chore_penalty_ledger (event_id, local_date)`** (Flyway V8) is claimed
  before automatic fines so a second worker cannot double-punish.
- Chore assignment already uses a pessimistic lock on the chore row.
- Missed-day increments lock the responsibility row before checking
  `lastIncrementDate`.

Use-case services talk to ports (`DebtRepository`, `ChoreRepository`,
`AuthRepository`, …). JPA implementations sit in `outbound-db`. Unit tests
use in-memory mocks; adapter tests use Testcontainers via `test-support`.

## Live updates

User mutations run on web. Job mutations (penalties, assignments) run on
worker. SSE connections exist only on web. In-process fan-out of Div/Web
listeners as `Group*ChangedPort` beans would double-push on web (local
call + LISTEN). Those listeners stay as components with public methods;
they are **not** port beans.

```
use case  --after commit-->  CompositeGroup*ChangedPort
                                    │
                                    ▼
                         PostgresNotifyLiveUpdates   (web and worker)
                                    │
                             NOTIFY choredebt_live
                                    │
                                    ▼
                      PostgresLiveUpdateSubscriber   (web only)
                                    │
                                    ▼
                           SseLiveUpdateHandler
                           ├─ WebLiveUpdateListener  → /app/events
                           └─ DivLiveUpdateListener  → /div/sse
```

Payload (`LiveUpdateMessage`): `DEBTS|CHORES|CODE:<groupId>:<refreshSplitter>`
on channel `choredebt_live`. NOTIFY uses a pooled JDBC connection. LISTEN
holds a dedicated DriverManager connection that is never returned to Hikari.

`notifyGroupDebtsChanged` (and chores/code) run **after commit** when a
Spring transaction is active, so clients never refresh from uncommitted rows.

## Daily chore job

`ChoreReminderScheduler` ticks every 15 minutes on the worker only.

For each group, `ProcessOneGroupDailyJobService` opens a **new** transaction
and `SELECT … FROM group_chore_settings WHERE group_id = ? FOR UPDATE SKIP LOCKED`.
No row means another worker (mis-scale) already holds the group; skip.

Always: assign due chores, increment missed days.

After the group’s local `reminderHour`, on a day not yet claimed:

1. Evaluate penalties (ledger claim, then `PunishmentService`).
2. Persist `last_reminder_local_date = today` (claim).
3. Commit (lock released).
4. `ReminderDeliveryPort.deliver` (Telegram). Failure is logged; the day
   stays claimed so the same reminder is not sent twice.

## Auth and sessions

- Browser: cookie session + CSRF (`inbound-web`).
- DivKit / JSON API: Bearer access JWT, refresh token digest in the database
  (`AuthRepositoryImpl`, Argon2 password hashes).
- Group join codes: `group_passwords`; rotation notifies live clients
  (`GroupCodeChangedPort`).

`AUTH_JWT_SECRET` is required on **both** containers because both scan
`outbound-db` auth types.

## Testing

| Layer             | Where                         | What                                                                                                  |
|-------------------|-------------------------------|-------------------------------------------------------------------------------------------------------|
| Domain / use case | `usecase/src/test`            | Services with in-memory ports; job skip-lock and claim                                                |
| Persistence       | `adapters/outbound-db`        | Testcontainers; sequences, skip locked, ledger, NOTIFY                                                |
| HTTP adapters     | `inbound-web`, `inbound-rest` | Controller/SSE unit tests                                                                             |
| App               | `web`, `worker`               | Web smoke (MockMvc); worker context (scheduler present, DivKit absent); LISTEN applies one SSE update |

Gradle `test` uses Spring profile `test`. Datasource comes from Testcontainers,
not `.env.local`.
