# Architecture proposals

State of the code: December 2026, after the move to Keycloak. How the system
works today is described in [ARCHITECTURE.md](ARCHITECTURE.md).

The module structure and the web/worker split are worth keeping: Keycloak and
notifications were added as new adapters without changes in the others. Below is
what will get in the way next, the most valuable first. Size: **S** stays inside
one module, **M** touches several, **L** also changes stored data or the Android
client.

| #  | Proposal                                                          | Size | What it prevents                                  |
|----|-------------------------------------------------------------------|------|---------------------------------------------------|
| 1  | [Make the group an entity](#1-make-the-group-an-entity)           | L    | Nobody can leave, be removed, or have a role      |
| 2  | [Keep cancelled operations](#2-keep-cancelled-operations)         | M    | A cancelled debt disappears without a trace       |
| 3  | [Outbox for outgoing messages](#3-outbox-for-outgoing-messages)   | M    | Messages lost on a restart or a network failure   |
| 4  | [Health checks and metrics](#4-health-checks-and-metrics)         | S    | A stuck bot or daily job goes unnoticed           |
| 5  | [Pipeline and backups](#5-pipeline-and-backups)                   | S    | Broken builds, lost accounts and balances         |
| 6  | [Browser login in the Android app](#6-browser-login-in-the-android-app) | L | The password passes through our server          |
| 7  | [Independent live updates](#7-independent-live-updates)           | M    | One slow client delays everybody                  |
| 8  | [Fewer queries for chores](#8-fewer-queries-for-chores)           | S    | Page time grows with the number of open chores    |
| 9  | [One fine, one operation](#9-one-fine-one-operation)              | S    | Several history cards for one overdue chore       |
| 10 | [Personal finance and push on Android](#10-personal-finance-and-push-on-android) | L | Features that exist only in the browser |
| 11 | [Tidy up](#11-tidy-up)                                            | S    | Small things that mislead new developers          |

## 1. Make the group an entity

**Now.** A group is only a number in `persons.group_id`, `chores`, `debts`,
`group_chore_settings`, and `group_invitations`. No table owns it and no foreign
key protects it. Every member may archive chores, change fines, and replace the
invitation. A person who shares a group with others cannot leave it, because
their debts would hang in the air.

**Proposal.** Add `groups (id, name, created_at)` and
`group_members (group_id, person_id, role, joined_at, left_at)`; make the other
tables refer to them. Somebody who leaves stays in the history with `left_at` and
gets no new debts or chores. Leaving requires a zero balance or an explicit
write-off. Start with two roles: owner and member. Several groups per person
become possible later without another migration.

## 2. Keep cancelled operations

**Now.** `DebtRepository.removeTransaction` deletes the rows. The counterpart gets
a notification, but afterwards nobody can see what was cancelled and by whom. Only
the latest operation of the group can be cancelled.

**Proposal.** Add `cancelled_at` and `cancelled_by` to `debts` and leave cancelled
rows out of the balance query. History shows them crossed out. The author can
then cancel any own operation, not only the latest one, because the order of
operations no longer matters for the sum. The `debts.update` event has to name
the cancelled operation too: now it carries only the newest one, so an open
Android app keeps showing a debt that was cancelled below an automatic fine.

## 3. Outbox for outgoing messages

**Now.** Push and Telegram messages are sent from memory after the commit. A
restart, or a push service that does not answer, loses them. The daily Telegram
reminder is not repeated, because the day is already claimed.

**Proposal.** Write the message to an `outbox` table in the same transaction and
let the worker send it: `FOR UPDATE SKIP LOCKED`, growing pauses between
attempts, a deadline after which the message is useless. `pushAfterCommit` is the
only place in the use cases that has to change. Web then needs only the public
push key.

## 4. Health checks and metrics

**Now.** Compose checks web with `GET /` and the worker with `pidof java`. A
worker whose bot lost its session or whose daily job fails every time still looks
healthy.

**Proposal.** Spring Boot Actuator on a separate internal port: database
readiness on web; time of the last successful daily job, bot session, and failed
deliveries on the worker. Alert when the job has not finished for an hour.

## 5. Pipeline and backups

**Now.** The repository has no CI configuration; `./gradlew deploy` runs the
checks on a developer's machine and pushes `latest`. There are two databases to
save now, ChoreDebt and Keycloak, and no description of backup and restore.

**Proposal.** Run `./gradlew check` and `bash -n` for the scripts on every push,
build images from `main` with the commit as the tag. Add a nightly `pg_dump` of
both databases and try a restore once: accounts and balances are only useful
together.

## 6. Browser login in the Android app

**Now.** The DivKit form sends the password to ChoreDebt, which passes it to
Keycloak with the direct access grant. OAuth 2.1 drops this grant, and two-factor
login, passkeys, and login through other services cannot work with it.

**Proposal.** Open Keycloak in a Custom Tab with a public client and PKCE and
return to the app by a verified link. Then delete `/auth/login`,
`/auth/register`, `/auth/restore`, and `RegisterPage`, and switch off *Direct
access grants* for the client.

## 7. Independent live updates

**Now.** The thread that listens to Postgres also writes to every open event
stream, so a client that reads slowly holds up the others on the same replica.
Notifications sent while the connection to Postgres is being restored are lost,
and open pages stay outdated until the next change.

**Proposal.** Let the listener only mark what is outdated for a person and leave
sending to a virtual thread per stream; repeated marks merge into one event. After
reconnecting, mark everything once.

## 8. Fewer queries for chores

**Now.** `GetOpenChoresService`, `ProcessOneGroupDailyJobService`, and
`EvaluateChorePenaltiesService` load the chore and the person of every open event
separately.

**Proposal.** Return open events together with the chore and the assignee from
one query (`ChoreEventRepository.listOpenItems`) and use it in all three places.

## 9. One fine, one operation

**Now.** `PunishmentService` gives every pair its own transaction id. An overdue
chore in a group of five leaves four cards in the history and sends four live
updates.

**Proposal.** Take one transaction id per chore and day, as `EachOweService` does
for a split.

## 10. Personal finance and push on Android

**Now.** Personal income and expenses and notifications exist only in the
browser. The services behind them know nothing about HTTP and can be reused.

**Proposal.** Add personal cards to `inbound-rest`. For notifications add a second
implementation of `PushDeliveryPort` for Firebase or RuStore and a composite that
sends to both, like `CompositeGroupDebtsChangedPort`.

## 11. Tidy up

- `gradle.properties` sets `org.gradle.configuration-caching`, which Gradle does
  not know. The property is `org.gradle.configuration-cache`; the build already
  works with it.
- `builder.kt`, `div`, and `div/EnumValues.txt` are leftovers of the first
  version, and `SplitterTemplate.kt`, `NavButtonTemplate.kt`, and `DebtsPage.kt`
  contain commented-out code.
- In-memory repositories for tests are repeated in `usecase`, `inbound-tg`,
  `inbound-rest`, and `inbound-web`. The `java-test-fixtures` plugin lets `usecase`
  share one set.
- `persons.pwd_hash` is needed only by the account migration. Drop it when
  everybody has moved to Keycloak.
- `/punish` duplicates automatic fines and is off by default; remove it with its
  flag `chore.legacy-punish-http`.
