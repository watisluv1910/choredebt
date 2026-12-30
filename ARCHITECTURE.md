# Architecture

ChoreDebt is a hexagonal (ports and adapters) Kotlin / Spring Boot system for
group debts and household chores. Two runnable apps share the same domain,
use cases, and PostgreSQL database. The classpath—not Spring profiles—decides
what each process can do.

Related docs: operational runbook in [README.md](README.md), agent notes in
[AGENTS.md](AGENTS.md), DivKit DSL only in [AGENTS-DIVKIT.md](AGENTS-DIVKIT.md),
planned improvements in [ARCHITECTURE-PROPOSALS.md](ARCHITECTURE-PROPOSALS.md).

## Why two processes

HTTP clients (browser and DivKit) need SSE connections and a public port.
Telegram long-polling and the daily chore job must not run twice. Scaling
means **N web replicas and one worker**.

| App    | Gradle module | Classpath                                                                                    | Does                                                                                  | Does not                                               |
|--------|---------------|----------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------|--------------------------------------------------------|
| Web    | `web`         | `inbound-web`, `inbound-rest`, `outbound-db`, `outbound-keycloak`, `outbound-push`, `usecase` | HTTP, cookies, Thymeleaf, DivKit, SSE, Postgres **LISTEN**, login, push               | Telegram polling, daily chore `@Scheduled` job         |
| Worker | `worker`      | `inbound-tg`, `outbound-db`, `outbound-push`, `usecase`                                      | Long-poll bot, `ChoreReminderScheduler`, reminder delivery, push, Postgres **NOTIFY** | Public HTTP, DivKit/Thymeleaf, SSE hubs, LISTEN, login |

There are no `web` / `worker` Spring profiles and no `chore.scheduling.enabled`
flags. If a type is not on the classpath, it is not a bean.

Default Compose is `postgres` + `choredebt-web` + `choredebt-worker`, plus
`keycloak` with `keycloak-postgres`. Both apps run Flyway; Postgres serializes
concurrent migrate. The worker has no host port. `BOT_TOKEN` belongs on the
worker only, the Keycloak client secret on web only.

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

browser ──login──► Keycloak ◄──tokens, keys, accounts── web
web, worker ──encrypted messages──► push services of browser vendors ──► devices
```

## Module map

Dependencies point inward. Adapters depend on `usecase`, never on each other.

```
web ─────┬── inbound-web ────────┐
         ├── inbound-rest ───────┤
         ├── outbound-keycloak ──┤
         ├── outbound-db ────────┤
         └── outbound-push ──────┼── usecase ── domain
worker ──┬── outbound-push ──────┤
         ├── outbound-db ────────┤
         └── inbound-tg ─────────┘

test-support (Testcontainers PostgreSQL for integration tests)
```

| Module                       | Role                                                                                                                 |
|------------------------------|----------------------------------------------------------------------------------------------------------------------|
| `domain`                     | Models and ports. No Spring, no JDBC, no HTTP.                                                                       |
| `usecase`                    | Application services. Orchestrates ports. Kotlin-logging, JPA annotations only where transactions are required.      |
| `adapters/inbound-web`       | Cookie session, Thymeleaf, HTMX, `GET /app/events`, service worker and manifest of the installed app.                |
| `adapters/inbound-rest`      | `/auth/**`, DivKit `/div/**`, `GET /div/sse`.                                                                        |
| `adapters/inbound-tg`        | Telegram long-poll (`BotBeans` when `bot.token` is not blank), `ChoreReminderScheduler`, `TelegramReminderDelivery`. |
| `adapters/outbound-db`       | JPA, Flyway, NOTIFY publisher, sequences, penalty ledger.                                                            |
| `adapters/outbound-keycloak` | `AuthRepository` and `BrowserLoginPort`: token endpoint, Admin API, token verification.                              |
| `adapters/outbound-push`     | `PushDeliveryPort`: encrypts messages and hands them to push services.                                               |
| `web`                        | `ChoredebtWebApplication`. LISTEN subscriber + SSE dispatch. Scheduling is only the SSE heartbeats.                  |
| `worker`                     | `ChoredebtWorkerApplication` with `WebApplicationType.NONE`.                                                         |

`web` and `worker` are thin Boot entrypoints plus process-specific wiring.
Telegram, HTTP, and persistence live in adapter modules so each app is a
classpath composition, not a copy of the business logic.

## Request paths

**Browser.** `/` is the login page or a redirect into `/app/**`; `/login` and
`/register` lead to Keycloak and back through `/login/callback`. Session cookies
and CSRF. Pages live in `inbound-web`. Every `POST` redirects to a page or
returns an HTMX fragment. Live refresh uses `EventSource("/app/events")`:
`live.js` fetches the page again and replaces only the regions marked
`data-live`, so a half-filled form stays.

**DivKit (native client).** `/div/auth`, `PATCH /div`, `GET /div/sse`,
`GET /div/history`, `POST /div/command`. Cards are built with `divan-dsl` in
`inbound-rest`. SSE event names include `snapshot`, `debts.update`,
`profile.update`.

**JSON auth.** `/auth/login` and related endpoints pass the credentials of the
native client to Keycloak and return its access/refresh pair. The worker does
not expose login HTTP and does not know Keycloak.

**Telegram.** When `bot.token` is set, the worker registers a long-polling bot
on a background thread. Commands go through `CommandParser` / `CommandHandler`
into the same use cases as HTTP. If the token is blank, the daily job still
runs; Telegram delivery no-ops.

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
- Recording and cancelling debts take a lock on the group's balances
  (`DebtRepository.lockBalances`), taking and completing a chore lock its event.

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

Payload (`LiveUpdateMessage`): `DEBTS|CHORES|MEMBERS:<groupId>:<refreshSplitter>`
on channel `choredebt_live`. NOTIFY uses a pooled JDBC connection. LISTEN
holds a dedicated DriverManager connection that is never returned to Hikari.

`notifyGroupDebtsChanged` (and chores/members) run **after commit** when a
Spring transaction is active, so clients never refresh from uncommitted rows.

An SSE request lives for hours. `spring.jpa.open-in-view` is off on web, otherwise
every open page would keep a pooled database connection.

## Notifications

Live updates refresh open pages; notifications reach people whose app is closed.

```
use case  --after commit-->  PushDeliveryPort ── WebPushDelivery (web and worker)
                                                      │  a few background threads
                                                      ▼
                           push_subscriptions ──► push service ──► sw.js ──► device
```

- Use cases call `pushAfterCommit` with recipients and a `PushMessage`; all texts
  are in `PushFormatter`. A message with the same `topic` replaces the previous one
  on the device.
- `pwa.js` subscribes the browser and sends the subscription to
  `/app/push/subscribe`; it repeats that whenever the app is opened from outside,
  because browsers replace subscriptions and another person may have signed in.
- The browser supplies the address the server will call, so `PushProperties.allows`
  accepts only known push services.
- Subscriptions the push service answers with `404` or `410` are deleted. Other
  failures are logged and the message is lost.
- `sw.js` caches only the offline page and its styles. Pages of the app hold
  private data and are never cached.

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
4. `PushDeliveryPort.deliver` to every person with open chores.
5. `ReminderDeliveryPort.deliver` (Telegram). Failure is logged; the day
   stays claimed so the same reminder is not sent twice.

## Auth and sessions

Keycloak owns accounts, passwords, and sessions. `persons.identity_subject` links
a person to the account; the row and its own group appear at the first login.

- Browser: authorization code flow with PKCE. `state`, `nonce`, and the verifier
  travel in a short-lived HTTP-only cookie, tokens in two more, so any replica can
  serve any request. An expired access token is refreshed by the interceptor.
  Unsafe methods need the double-submit CSRF token.
- DivKit / JSON API: the client keeps the token pair and sends
  `Authorization: Bearer`. Its login form uses the direct access grant.
- `KeycloakTokenVerifier` checks signature, issuer, type, client, and expiry with
  cached keys, so a request with a fresh token does not need Keycloak. When it
  does not answer, a refresh fails with `Unavailable` and cookies are kept.
- Joining a group: `group_invitations` holds one unguessable link per group, valid
  for a week; joining notifies live clients (`GroupMembersChangedPort`).

## Testing

| Layer             | Where                         | What                                                                                                  |
|-------------------|-------------------------------|-------------------------------------------------------------------------------------------------------|
| Domain / use case | `usecase/src/test`            | Services with in-memory ports; job skip-lock and claim                                                |
| Persistence       | `adapters/outbound-db`        | Testcontainers; sequences, skip locked, ledger, NOTIFY                                                |
| Outbound HTTP     | `outbound-keycloak`, `outbound-push` | Local HTTP stand-ins: real JWTs, decrypted push messages                                       |
| HTTP adapters     | `inbound-web`, `inbound-rest` | Controller/SSE unit tests                                                                             |
| App               | `web`, `worker`               | Web smoke (MockMvc); worker context (scheduler present, DivKit absent); LISTEN applies one SSE update |

Gradle `test` uses Spring profile `test`. Datasource comes from Testcontainers,
not `.env.local`.
